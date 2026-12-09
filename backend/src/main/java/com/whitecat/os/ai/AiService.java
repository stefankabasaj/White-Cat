package com.whitecat.os.ai;

import com.whitecat.os.ai.AiDtos.AiActionView;
import com.whitecat.os.ai.AiDtos.AiRequestView;
import com.whitecat.os.ai.AiDtos.AiStatus;
import com.whitecat.os.ai.LlmClient.LlmResult;
import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.organization.OrganizationService;
import com.whitecat.os.project.ProjectDtos.TaskRequest;
import com.whitecat.os.project.ProjectDtos.TaskView;
import com.whitecat.os.project.ProjectRepository;
import com.whitecat.os.project.TaskService;
import com.whitecat.os.project.TaskStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The model can answer and PROPOSE tasks; it can never change data. A proposal only becomes a task when a person
 * with MEMBER rights approves it, and then the task is created through {@link TaskService} as that person, so
 * the normal permission, tenant and validation rules apply. This class is deliberately not transactional: the
 * slow model call must not hold a database transaction (persistence goes through {@link AiStore}).
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final LlmClient llm;
    private final AiProperties properties;
    private final AiStore store;
    private final AiContextService context;
    private final ProjectRepository projects;
    private final OrganizationService organizations;
    private final TaskService tasks;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final ConcurrentHashMap<UUID, AtomicInteger> inFlight = new ConcurrentHashMap<>();

    public AiService(LlmClient llm, AiProperties properties, AiStore store, AiContextService context,
                     ProjectRepository projects, OrganizationService organizations, TaskService tasks,
                     AuditService audit, TransactionTemplate tx) {
        this.llm = llm;
        this.properties = properties;
        this.store = store;
        this.context = context;
        this.projects = projects;
        this.organizations = organizations;
        this.tasks = tasks;
        this.audit = audit;
        this.tx = tx;
    }

    public AiStatus status(UUID organizationId) {
        return new AiStatus(llm.configured(), llm.configured() ? llm.model() : null,
                properties.monthlyRequestLimit(), store.usedThisMonth(organizationId));
    }

    public PageResponse<AiRequestView> list(UUID organizationId, int page, int size) {
        return store.list(organizationId, page, size);
    }

    public AiRequestView ask(CurrentUser actor, String rawPrompt) {
        UUID orgId = actor.organizationId();
        String prompt = rawPrompt == null ? "" : rawPrompt.strip();
        if (prompt.isEmpty()) {
            throw ApiException.badRequest("EMPTY_PROMPT", "Write a request first");
        }
        if (!llm.configured()) {
            throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED",
                    "The AI workspace is not configured on this server");
        }
        // Requests still waiting for the model are counted too, so concurrent requests cannot overshoot the
        // monthly limit. In-process only: correct for the single backend instance this project ships with.
        AtomicInteger running = inFlight.computeIfAbsent(orgId, k -> new AtomicInteger());
        synchronized (running) {
            if (store.usedThisMonth(orgId) + running.get() >= properties.monthlyRequestLimit()) {
                throw ApiException.tooManyRequests("This organization has used its "
                        + properties.monthlyRequestLimit() + " AI requests for this month");
            }
            running.incrementAndGet();
        }
        try {
            String data = context.build(orgId, organizations.get(orgId).getCurrency());
            String user = data + "\n\nRequest from " + AiContextFormatter.clean(actor.email(), 80) + ":\n" + prompt;

            LlmResult result;
            try {
                result = llm.complete(AiContextFormatter.SYSTEM_PROMPT, user);
            } catch (ApiException e) {
                store.saveFailed(actor, prompt, llm.model(), e.getMessage());
                throw e;
            } catch (RuntimeException e) {
                log.warn("AI request failed unexpectedly: {}", e.getClass().getSimpleName());
                store.saveFailed(actor, prompt, llm.model(), "The AI request failed");
                throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "AI_UPSTREAM_ERROR",
                        "The AI request failed");
            }
            List<AiProposal> proposals = AiProposals.sanitize(result.actions(), id -> projects.existsByIdAndOrganizationId(id, orgId),
                    LocalDate.now());
            return store.saveCompleted(actor, prompt, llm.model(), result, proposals);
        } finally {
            running.decrementAndGet(); // after the request row is saved, so it is never counted twice or not at all
        }
    }

    public AiActionView approve(CurrentUser actor, UUID actionId) {
        UUID orgId = actor.organizationId();
        AiAction action = store.requireAction(orgId, actionId);
        if (action.getType() != AiActionType.CREATE_TASK) {
            throw ApiException.badRequest("UNSUPPORTED_ACTION", "This kind of proposal cannot be executed");
        }
        // Claim, task creation and EXECUTED are one transaction: a crash or error can never leave the proposal
        // APPROVED without a task. On failure everything rolls back and the failure is recorded separately.
        try {
            tx.executeWithoutResult(status -> {
                store.decide(actor, actionId, AiActionStatus.APPROVED); // 409 if someone decided first
                TaskView task = tasks.create(actor, new TaskRequest(action.getProjectId(), action.getTitle(),
                        action.getDescription(), TaskStatus.TODO, action.getPriority(), null, action.getDueDate()));
                store.finish(actor, actionId, AiActionStatus.EXECUTED, task.id(), null);
                audit.record(orgId, actor.userId(), "ai.action_approved", "ai_action", actionId,
                        "Approved AI-proposed task " + action.getTitle());
            });
        } catch (ApiException e) {
            if (!"ACTION_ALREADY_DECIDED".equals(e.getCode())) {
                store.fail(actor, actionId, e.getMessage());
            }
            throw e;
        } catch (RuntimeException e) {
            log.warn("Approving AI action {} failed", actionId, e);
            store.fail(actor, actionId, "Unexpected error while creating the task");
            throw e;
        }
        return store.view(orgId, actionId);
    }

    public AiActionView reject(CurrentUser actor, UUID actionId) {
        UUID orgId = actor.organizationId();
        AiAction action = store.requireAction(orgId, actionId);
        store.decide(actor, actionId, AiActionStatus.REJECTED);
        audit.record(orgId, actor.userId(), "ai.action_rejected", "ai_action", actionId,
                "Rejected AI-proposed task " + action.getTitle());
        return store.view(orgId, actionId);
    }
}
