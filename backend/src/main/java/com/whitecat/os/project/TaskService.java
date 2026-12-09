package com.whitecat.os.project;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.project.ProjectDtos.TaskRequest;
import com.whitecat.os.project.ProjectDtos.TaskView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final Map<String, String> SORTS = Map.of(
            "title", "title", "status", "status", "priority", "priority", "dueDate", "dueDate",
            "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final TaskRepository tasks;
    private final ProjectRepository projects;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final AuditService audit;

    public TaskService(TaskRepository tasks, ProjectRepository projects, MembershipRepository memberships,
                       UserRepository users, AuditService audit) {
        this.tasks = tasks;
        this.projects = projects;
        this.memberships = memberships;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskView> list(UUID organizationId, String q, UUID projectId, TaskStatus status,
                                       TaskPriority priority, UUID assigneeId, int page, int size,
                                       String sort, String dir) {
        Specification<Task> spec = Specification.where(Specs.<Task>organization(organizationId))
                .and(Specs.<Task>containsAny(q, "title", "description"))
                .and(Specs.<Task>equal("projectId", projectId))
                .and(Specs.<Task>equal("status", status))
                .and(Specs.<Task>equal("priority", priority))
                .and(Specs.<Task>equal("assigneeId", assigneeId));
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "updatedAt", Sort.Direction.DESC);
        var result = tasks.findAll(spec, pageable);
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional
    public TaskView create(CurrentUser actor, TaskRequest request) {
        UUID orgId = actor.organizationId();
        Project project = requireProject(orgId, request.projectId());
        validateAssignee(orgId, request.assigneeId());
        Task task = new Task(orgId, project.getId(), actor.userId(), false);
        applyRequest(task, request);
        task.changeStatus(request.status(), Instant.now());
        tasks.save(task);
        audit.record(orgId, actor.userId(), "task.created", "task", task.getId(),
                "Created task " + task.getTitle() + " in " + project.getName());
        return toViews(orgId, List.of(task)).get(0);
    }

    /** A task never changes project; to move work between projects, create it again. */
    @Transactional
    public TaskView update(CurrentUser actor, UUID id, TaskRequest request) {
        UUID orgId = actor.organizationId();
        Task task = require(orgId, id);
        if (!task.getProjectId().equals(request.projectId())) {
            throw ApiException.badRequest("PROJECT_IMMUTABLE", "A task cannot be moved to another project");
        }
        validateAssignee(orgId, request.assigneeId());
        applyRequest(task, request);
        task.changeStatus(request.status(), Instant.now());
        audit.record(orgId, actor.userId(), "task.updated", "task", task.getId(), "Updated task " + task.getTitle());
        return toViews(orgId, List.of(task)).get(0);
    }

    @Transactional
    public TaskView moveToStatus(CurrentUser actor, UUID id, TaskStatus status) {
        UUID orgId = actor.organizationId();
        Task task = require(orgId, id);
        if (task.getStatus() != status) {
            task.changeStatus(status, Instant.now());
            audit.record(orgId, actor.userId(), "task.status_changed", "task", task.getId(),
                    task.getTitle() + " set to " + status);
        }
        return toViews(orgId, List.of(task)).get(0);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Task task = require(actor.organizationId(), id);
        tasks.delete(task);
        audit.record(actor.organizationId(), actor.userId(), "task.deleted", "task", id,
                "Deleted task " + task.getTitle());
    }

    private Task require(UUID organizationId, UUID id) {
        return tasks.findByIdAndOrganizationId(id, organizationId).orElseThrow(() -> ApiException.notFound("Task"));
    }

    private Project requireProject(UUID organizationId, UUID projectId) {
        return projects.findByIdAndOrganizationId(projectId, organizationId)
                .orElseThrow(() -> ApiException.badRequest("INVALID_PROJECT", "The selected project does not exist"));
    }

    private void validateAssignee(UUID organizationId, UUID assigneeId) {
        if (assigneeId != null && !memberships.existsByUserIdAndOrganizationId(assigneeId, organizationId)) {
            throw ApiException.badRequest("INVALID_ASSIGNEE", "The assignee is not a member of this organization");
        }
    }

    private static void applyRequest(Task task, TaskRequest r) {
        task.apply(r.title().trim(), Texts.trimToNull(r.description()), r.priority(), r.assigneeId(), r.dueDate());
    }

    private List<TaskView> toViews(UUID organizationId, List<Task> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        Set<UUID> projectIds = items.stream().map(Task::getProjectId).collect(Collectors.toSet());
        Map<UUID, String> projectNames = projects.findAllById(projectIds).stream()
                .filter(p -> p.getOrganizationId().equals(organizationId))
                .collect(Collectors.toMap(Project::getId, Project::getName));
        Set<UUID> assigneeIds = items.stream().map(Task::getAssigneeId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> assigneeNames = assigneeIds.isEmpty() ? Map.of()
                : users.findAllById(assigneeIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return items.stream().map(t -> new TaskView(t.getId(), t.getProjectId(), projectNames.get(t.getProjectId()),
                t.getTitle(), t.getDescription(), t.getStatus(), t.getPriority(), t.getAssigneeId(),
                t.getAssigneeId() == null ? null : assigneeNames.get(t.getAssigneeId()),
                t.getDueDate(), t.getCompletedAt(), t.isDemo(), t.getCreatedAt(), t.getUpdatedAt())).toList();
    }
}
