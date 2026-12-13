package com.whitecat.os.project;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.crm.Company;
import com.whitecat.os.crm.CompanyRepository;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.project.ProjectDtos.ProjectRequest;
import com.whitecat.os.project.ProjectDtos.ProjectView;
import java.math.RoundingMode;
import java.util.HashMap;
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
public class ProjectService {

    private static final Map<String, String> SORTS = Map.of(
            "name", "name", "status", "status", "dueDate", "dueDate", "createdAt", "createdAt",
            "updatedAt", "updatedAt");

    private record TaskProgress(long total, long done) {
        private static final TaskProgress EMPTY = new TaskProgress(0, 0);

        TaskProgress add(TaskStatus status, long count) {
            return new TaskProgress(total + count, done + (status == TaskStatus.DONE ? count : 0));
        }
    }

    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final CompanyRepository companies;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final AuditService audit;

    public ProjectService(ProjectRepository projects, TaskRepository tasks, CompanyRepository companies,
                          MembershipRepository memberships, UserRepository users, AuditService audit) {
        this.projects = projects;
        this.tasks = tasks;
        this.companies = companies;
        this.memberships = memberships;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectView> list(UUID organizationId, String q, ProjectStatus status, UUID companyId,
                                          int page, int size, String sort, String dir) {
        Specification<Project> spec = Specification.where(Specs.<Project>organization(organizationId))
                .and(Specs.<Project>containsAny(q, "name", "description"))
                .and(Specs.<Project>equal("status", status))
                .and(Specs.<Project>equal("companyId", companyId));
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "updatedAt", Sort.Direction.DESC);
        var result = projects.findAll(spec, pageable);
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional(readOnly = true)
    public ProjectView get(UUID organizationId, UUID id) {
        return toViews(organizationId, List.of(require(organizationId, id))).get(0);
    }

    @Transactional
    public ProjectView create(CurrentUser actor, ProjectRequest request) {
        UUID orgId = actor.organizationId();
        validate(orgId, request);
        Project project = new Project(orgId, actor.userId(), false);
        applyRequest(project, request);
        projects.save(project);
        audit.record(orgId, actor.userId(), "project.created", "project", project.getId(),
                "Created project " + project.getName());
        return toViews(orgId, List.of(project)).get(0);
    }

    @Transactional
    public ProjectView update(CurrentUser actor, UUID id, ProjectRequest request) {
        UUID orgId = actor.organizationId();
        Project project = requireForUpdate(orgId, id);
        validate(orgId, request);
        applyRequest(project, request);
        audit.record(orgId, actor.userId(), "project.updated", "project", project.getId(),
                "Updated project " + project.getName());
        return toViews(orgId, List.of(project)).get(0);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Project project = requireForUpdate(actor.organizationId(), id);
        projects.delete(project); // its tasks are removed by ON DELETE CASCADE
        audit.record(actor.organizationId(), actor.userId(), "project.deleted", "project", id,
                "Deleted project " + project.getName());
    }

    Project require(UUID organizationId, UUID id) {
        return projects.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Project"));
    }

    private Project requireForUpdate(UUID organizationId, UUID id) {
        return projects.findForUpdate(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Project"));
    }

    private void validate(UUID organizationId, ProjectRequest r) {
        if (r.startDate() != null && r.dueDate() != null && r.dueDate().isBefore(r.startDate())) {
            throw ApiException.badRequest("INVALID_DATES", "The due date cannot be before the start date");
        }
        if (r.companyId() != null && !companies.existsByIdAndOrganizationId(r.companyId(), organizationId)) {
            throw ApiException.badRequest("INVALID_COMPANY", "The selected company does not exist");
        }
        if (r.ownerId() != null && !memberships.existsByUserIdAndOrganizationId(r.ownerId(), organizationId)) {
            throw ApiException.badRequest("INVALID_OWNER", "The selected owner is not a member of this organization");
        }
    }

    private static void applyRequest(Project project, ProjectRequest r) {
        project.apply(r.name().trim(), Texts.trimToNull(r.description()), r.status(), r.companyId(), r.ownerId(),
                r.startDate(), r.dueDate(), r.budget() == null ? null : r.budget().setScale(2, RoundingMode.HALF_UP));
    }

    /** Resolves names and task progress with a few batched, tenant-scoped queries (no N+1). */
    private List<ProjectView> toViews(UUID organizationId, List<Project> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        Set<UUID> companyIds = items.stream().map(Project::getCompanyId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companies.findByOrganizationIdAndIdIn(organizationId, companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getName));
        Set<UUID> ownerIds = items.stream().map(Project::getOwnerId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> ownerNames = ownerIds.isEmpty() ? Map.of()
                : users.findAllById(ownerIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));

        Map<UUID, TaskProgress> progress = new HashMap<>();
        List<UUID> projectIds = items.stream().map(Project::getId).toList();
        for (Object[] row : tasks.countByProjectAndStatus(organizationId, projectIds)) {
            UUID projectId = (UUID) row[0];
            TaskStatus status = (TaskStatus) row[1];
            long count = ((Number) row[2]).longValue();
            progress.compute(projectId, (id, current) ->
                    (current == null ? TaskProgress.EMPTY : current).add(status, count));
        }

        return items.stream().map(project -> {
            TaskProgress counts = progress.getOrDefault(project.getId(), TaskProgress.EMPTY);
            return new ProjectView(project.getId(), project.getName(), project.getDescription(), project.getStatus(),
                    project.getCompanyId(), project.getCompanyId() == null ? null : companyNames.get(project.getCompanyId()),
                    project.getOwnerId(), project.getOwnerId() == null ? null : ownerNames.get(project.getOwnerId()),
                    project.getStartDate(), project.getDueDate(), project.getBudget(),
                    counts.total(), counts.done(), project.isDemo(), project.getCreatedAt(), project.getUpdatedAt());
        }).toList();
    }
}
