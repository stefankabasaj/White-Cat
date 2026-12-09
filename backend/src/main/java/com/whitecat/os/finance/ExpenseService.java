package com.whitecat.os.finance;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.finance.FinanceDtos.ExpenseRequest;
import com.whitecat.os.finance.FinanceDtos.ExpenseView;
import com.whitecat.os.project.Project;
import com.whitecat.os.project.ProjectRepository;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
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
public class ExpenseService {

    private static final Map<String, String> SORTS = Map.of(
            "description", "description", "category", "category", "amount", "amount",
            "expenseDate", "expenseDate", "createdAt", "createdAt");

    private final ExpenseRepository expenses;
    private final ProjectRepository projects;
    private final AuditService audit;

    public ExpenseService(ExpenseRepository expenses, ProjectRepository projects, AuditService audit) {
        this.expenses = expenses;
        this.projects = projects;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseView> list(UUID organizationId, String q, ExpenseCategory category, UUID projectId,
                                          LocalDate from, LocalDate to, int page, int size, String sort,
                                          String dir) {
        Specification<Expense> spec = Specification.where(Specs.<Expense>organization(organizationId))
                .and(Specs.<Expense>containsAny(q, "description", "vendor"))
                .and(Specs.<Expense>equal("category", category))
                .and(Specs.<Expense>equal("projectId", projectId));
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.<LocalDate>get("expenseDate"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.<LocalDate>get("expenseDate"), to));
        }
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "expenseDate", Sort.Direction.DESC);
        var result = expenses.findAll(spec, pageable);
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional
    public ExpenseView create(CurrentUser actor, ExpenseRequest request) {
        UUID orgId = actor.organizationId();
        validate(orgId, request);
        Expense expense = new Expense(orgId, actor.userId(), false);
        applyRequest(expense, request);
        expenses.save(expense);
        audit.record(orgId, actor.userId(), "expense.created", "expense", expense.getId(),
                "Recorded expense " + expense.getDescription());
        return toViews(orgId, List.of(expense)).get(0);
    }

    @Transactional
    public ExpenseView update(CurrentUser actor, UUID id, ExpenseRequest request) {
        UUID orgId = actor.organizationId();
        Expense expense = require(orgId, id);
        validate(orgId, request);
        applyRequest(expense, request);
        audit.record(orgId, actor.userId(), "expense.updated", "expense", expense.getId(),
                "Updated expense " + expense.getDescription());
        return toViews(orgId, List.of(expense)).get(0);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Expense expense = require(actor.organizationId(), id);
        expenses.delete(expense);
        audit.record(actor.organizationId(), actor.userId(), "expense.deleted", "expense", id,
                "Deleted expense " + expense.getDescription());
    }

    private Expense require(UUID organizationId, UUID id) {
        return expenses.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Expense"));
    }

    private void validate(UUID organizationId, ExpenseRequest r) {
        if (r.projectId() != null && !projects.existsByIdAndOrganizationId(r.projectId(), organizationId)) {
            throw ApiException.badRequest("INVALID_PROJECT", "The selected project does not exist");
        }
    }

    private static void applyRequest(Expense expense, ExpenseRequest r) {
        expense.apply(r.description().trim(), r.category(), Texts.trimToNull(r.vendor()),
                r.amount().setScale(2, RoundingMode.HALF_UP), r.expenseDate(), r.projectId());
    }

    private List<ExpenseView> toViews(UUID organizationId, Collection<Expense> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<UUID> projectIds = list.stream().map(Expense::getProjectId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> projectNames = projectIds.isEmpty() ? Map.of()
                : projects.findByOrganizationIdAndIdIn(organizationId, projectIds).stream()
                        .collect(Collectors.toMap(Project::getId, Project::getName));
        return list.stream().map(e -> new ExpenseView(e.getId(), e.getDescription(), e.getCategory(), e.getVendor(),
                e.getAmount(), e.getExpenseDate(), e.getProjectId(),
                e.getProjectId() == null ? null : projectNames.get(e.getProjectId()),
                e.isDemo(), e.getCreatedAt(), e.getUpdatedAt())).toList();
    }
}
