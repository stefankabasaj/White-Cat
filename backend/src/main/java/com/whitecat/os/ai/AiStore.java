package com.whitecat.os.ai;

import com.whitecat.os.ai.AiDtos.AiActionView;
import com.whitecat.os.ai.AiDtos.AiRequestView;
import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Role;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.organization.OrganizationRepository;
import com.whitecat.os.project.Project;
import com.whitecat.os.project.ProjectRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** All AI persistence. Kept separate from {@link AiService} so the slow model call never holds a transaction. */
@Service
public class AiStore {

    private final AiRequestRepository requests;
    private final AiActionRepository actions;
    private final ProjectRepository projects;
    private final UserRepository users;
    private final AuditService audit;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;

    public AiStore(AiRequestRepository requests, AiActionRepository actions, ProjectRepository projects,
                   UserRepository users, AuditService audit, MembershipRepository memberships,
                   OrganizationRepository organizations) {
        this.requests = requests;
        this.actions = actions;
        this.projects = projects;
        this.users = users;
        this.audit = audit;
        this.memberships = memberships;
        this.organizations = organizations;
    }

    @Transactional
    public void saveFailed(CurrentUser actor, String prompt, String model, String error) {
        requireCurrentWriter(actor);
        requests.save(new AiRequest(actor.organizationId(), actor.userId(), prompt, null, AiRequestStatus.FAILED,
                truncate(error, 300), model, 0, 0));
        audit.record(actor.organizationId(), actor.userId(), "ai.request_failed", "ai_request", null,
                "AI request failed");
    }

    @Transactional
    public AiRequestView saveCompleted(CurrentUser actor, String prompt, String model, LlmClient.LlmResult result,
                                       List<AiProposal> proposals) {
        requireCurrentWriter(actor);
        AiRequest request = requests.save(new AiRequest(actor.organizationId(), actor.userId(), prompt,
                result.reply(), AiRequestStatus.COMPLETED, null, model, result.inputTokens(), result.outputTokens()));
        List<AiAction> saved = new ArrayList<>();
        for (AiProposal proposal : proposals) {
            saved.add(actions.save(new AiAction(actor.organizationId(), request.getId(), proposal.projectId(),
                    proposal.title(), proposal.description(), proposal.priority(), proposal.dueDate(),
                    proposal.reason())));
        }
        audit.record(actor.organizationId(), actor.userId(), "ai.request", "ai_request", request.getId(),
                "Asked the AI workspace (" + saved.size() + " proposed " + (saved.size() == 1 ? "action" : "actions") + ")");
        return toViews(actor.organizationId(), List.of(request)).get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<AiRequestView> list(UUID organizationId, int page, int size) {
        var result = requests.findByOrganizationId(organizationId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional(readOnly = true)
    public AiAction requireAction(UUID organizationId, UUID id) {
        return actions.findByIdAndOrganizationId(id, organizationId).orElseThrow(() -> ApiException.notFound("Action"));
    }

    /** Claims the proposal for a decision; throws 409 if it was already decided. */
    @Transactional
    public void decide(CurrentUser actor, UUID actionId, AiActionStatus to) {
        int changed = actions.decide(actionId, actor.organizationId(), to, actor.userId(), Instant.now());
        if (changed == 0) {
            throw ApiException.conflict("ACTION_ALREADY_DECIDED", "This proposal was already approved or rejected");
        }
    }

    @Transactional
    public void finish(CurrentUser actor, UUID actionId, AiActionStatus to, UUID taskId, String error) {
        actions.finish(actionId, actor.organizationId(), to, taskId, truncate(error, 300));
    }

    /** Marks a still-pending proposal as FAILED; a no-op if somebody else decided it meanwhile. */
    @Transactional
    public void fail(CurrentUser actor, UUID actionId, String error) {
        actions.failPending(actionId, actor.organizationId(), actor.userId(), Instant.now(), truncate(error, 300));
    }

    @Transactional(readOnly = true)
    public AiActionView view(UUID organizationId, UUID actionId) {
        AiAction action = requireAction(organizationId, actionId);
        return toActionViews(organizationId, List.of(action)).get(0);
    }

    private List<AiRequestView> toViews(UUID organizationId, Collection<AiRequest> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<AiAction>> byRequest = new HashMap<>();
        for (AiAction a : actions.findByOrganizationIdAndRequestIdInOrderByCreatedAtAsc(organizationId,
                list.stream().map(AiRequest::getId).toList())) {
            byRequest.computeIfAbsent(a.getRequestId(), k -> new ArrayList<>()).add(a);
        }
        List<AiAction> all = byRequest.values().stream().flatMap(List::stream).toList();
        Map<UUID, AiActionView> viewById = toActionViews(organizationId, all).stream()
                .collect(Collectors.toMap(AiActionView::id, v -> v));
        Set<UUID> userIds = list.stream().map(AiRequest::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> userNames = userIds.isEmpty() ? Map.of()
                : users.findAllById(userIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return list.stream().map(r -> new AiRequestView(r.getId(), r.getPrompt(), r.getReply(), r.getStatus(),
                r.getError(), r.getModel(), r.getInputTokens(), r.getOutputTokens(),
                r.getUserId() == null ? null : userNames.get(r.getUserId()), r.getCreatedAt(),
                byRequest.getOrDefault(r.getId(), List.of()).stream().map(a -> viewById.get(a.getId())).toList())).toList();
    }

    private List<AiActionView> toActionViews(UUID organizationId, Collection<AiAction> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<UUID> projectIds = list.stream().map(AiAction::getProjectId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> projectNames = projectIds.isEmpty() ? Map.of()
                : projects.findByOrganizationIdAndIdIn(organizationId, projectIds).stream()
                        .collect(Collectors.toMap(Project::getId, Project::getName));
        Set<UUID> deciderIds = list.stream().map(AiAction::getDecidedBy).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> deciderNames = deciderIds.isEmpty() ? Map.of()
                : users.findAllById(deciderIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return list.stream().map(a -> new AiActionView(a.getId(), a.getType(), a.getStatus(), a.getProjectId(),
                a.getProjectId() == null ? null : projectNames.get(a.getProjectId()), a.getTitle(), a.getDescription(),
                a.getPriority(), a.getDueDate(), a.getReason(),
                a.getDecidedBy() == null ? null : deciderNames.get(a.getDecidedBy()), a.getDecidedAt(),
                a.getResultTaskId(), a.getError())).toList();
    }

    private void requireCurrentWriter(CurrentUser actor) {
        // Do not hold these locks during the external AI call. Recheck immediately
        // before committing or returning provider output to the caller.
        organizations.lockMembershipChanges(actor.organizationId());
        users.findForCredentialChange(actor.userId())
                .filter(User::isEnabled)
                .filter(user -> user.getCredentialVersion().equals(actor.credentialVersion()))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        memberships.findEnabledPrincipal(actor.userId(), actor.organizationId())
                .filter(principal -> principal.atLeast(Role.MEMBER))
                .orElseThrow(() -> ApiException.forbidden("Your AI workspace permissions changed"));
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 1) + "…";
    }
}
