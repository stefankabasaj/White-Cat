package com.whitecat.os.finance;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.crm.Company;
import com.whitecat.os.crm.CompanyRepository;
import com.whitecat.os.finance.FinanceDtos.InvoiceRequest;
import com.whitecat.os.finance.FinanceDtos.InvoiceView;
import com.whitecat.os.finance.FinanceDtos.ItemRequest;
import com.whitecat.os.finance.FinanceDtos.ItemView;
import com.whitecat.os.project.Project;
import com.whitecat.os.project.ProjectRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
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
public class InvoiceService {

    private static final Map<String, String> SORTS = Map.of(
            "number", "number", "status", "status", "issueDate", "issueDate", "dueDate", "dueDate",
            "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final InvoiceRepository invoices;
    private final InvoiceItemRepository items;
    private final CompanyRepository companies;
    private final ProjectRepository projects;
    private final AuditService audit;

    public InvoiceService(InvoiceRepository invoices, InvoiceItemRepository items, CompanyRepository companies,
                          ProjectRepository projects, AuditService audit) {
        this.invoices = invoices;
        this.items = items;
        this.companies = companies;
        this.projects = projects;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceView> list(UUID organizationId, String q, InvoiceStatus status, UUID companyId,
                                          UUID projectId, Boolean overdue, int page, int size, String sort,
                                          String dir) {
        Specification<Invoice> spec = Specification.where(Specs.<Invoice>organization(organizationId))
                .and(Specs.<Invoice>containsAny(q, "number", "notes"))
                .and(Specs.<Invoice>equal("status", status))
                .and(Specs.<Invoice>equal("companyId", companyId))
                .and(Specs.<Invoice>equal("projectId", projectId));
        if (Boolean.TRUE.equals(overdue)) {
            LocalDate today = LocalDate.now();
            spec = spec.and((root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), InvoiceStatus.SENT), cb.lessThan(root.<LocalDate>get("dueDate"), today)));
        }
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "issueDate", Sort.Direction.DESC);
        var result = invoices.findAll(spec, pageable);
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional(readOnly = true)
    public InvoiceView get(UUID organizationId, UUID id) {
        return toViews(organizationId, List.of(require(organizationId, id))).get(0);
    }

    @Transactional
    public InvoiceView create(CurrentUser actor, InvoiceRequest request) {
        UUID orgId = actor.organizationId();
        validate(orgId, request);
        invoices.lockNumbering(orgId); // released at commit
        long next = Math.addExact(invoices.lastNumber(orgId), 1);
        invoices.advanceNumber(orgId, next);
        String number = String.format(java.util.Locale.ROOT, "INV-%04d", next);
        Invoice invoice = new Invoice(orgId, number, actor.userId(), false);
        invoice.apply(request.companyId(), request.projectId(), request.issueDate(), request.dueDate(),
                Texts.trimToNull(request.notes()));
        invoices.save(invoice);
        saveItems(orgId, invoice.getId(), request.items());
        audit.record(orgId, actor.userId(), "invoice.created", "invoice", invoice.getId(),
                "Created invoice " + number);
        return toViews(orgId, List.of(invoice)).get(0);
    }

    /** Only drafts can be edited. */
    @Transactional
    public InvoiceView update(CurrentUser actor, UUID id, InvoiceRequest request) {
        UUID orgId = actor.organizationId();
        Invoice invoice = requireForUpdate(orgId, id);
        if (invoice.getStatus() != InvoiceStatus.DRAFT) {
            throw ApiException.conflict("INVOICE_LOCKED", "Only draft invoices can be edited. Move it back to draft first.");
        }
        validate(orgId, request);
        invoice.apply(request.companyId(), request.projectId(), request.issueDate(), request.dueDate(),
                Texts.trimToNull(request.notes()));
        items.deleteByInvoice(orgId, invoice.getId());
        saveItems(orgId, invoice.getId(), request.items());
        audit.record(orgId, actor.userId(), "invoice.updated", "invoice", invoice.getId(),
                "Updated invoice " + invoice.getNumber());
        return toViews(orgId, List.of(invoice)).get(0);
    }

    @Transactional
    public InvoiceView changeStatus(CurrentUser actor, UUID id, InvoiceStatus status) {
        UUID orgId = actor.organizationId();
        Invoice invoice = requireForUpdate(orgId, id);
        if (invoice.getStatus() != status) {
            if (!invoice.getStatus().allowedNext().contains(status)) {
                throw ApiException.conflict("INVALID_TRANSITION",
                        "An invoice cannot go from " + invoice.getStatus() + " to " + status);
            }
            if (status == InvoiceStatus.SENT && invoice.getStatus() == InvoiceStatus.DRAFT
                    && totalOf(orgId, invoice.getId()).signum() <= 0) {
                throw ApiException.badRequest("EMPTY_INVOICE", "An invoice with a total of zero cannot be sent");
            }
            invoice.changeStatus(status, Instant.now());
            audit.record(orgId, actor.userId(), "invoice.status_changed", "invoice", invoice.getId(),
                    invoice.getNumber() + " set to " + status);
        }
        return toViews(orgId, List.of(invoice)).get(0);
    }

    /** Only drafts and voided invoices can be deleted. */
    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Invoice invoice = requireForUpdate(actor.organizationId(), id);
        if (invoice.getStatus() == InvoiceStatus.SENT || invoice.getStatus() == InvoiceStatus.PAID) {
            throw ApiException.conflict("INVOICE_LOCKED", "Move a sent invoice to void before deleting it. Paid invoices must first return to sent.");
        }
        invoices.delete(invoice); // line items are removed by ON DELETE CASCADE
        audit.record(actor.organizationId(), actor.userId(), "invoice.deleted", "invoice", id,
                "Deleted invoice " + invoice.getNumber());
    }

    private Invoice requireForUpdate(UUID organizationId, UUID id) {
        return invoices.findForUpdate(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Invoice"));
    }

    private Invoice require(UUID organizationId, UUID id) {
        return invoices.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Invoice"));
    }

    private void validate(UUID organizationId, InvoiceRequest r) {
        if (r.dueDate().isBefore(r.issueDate())) {
            throw ApiException.badRequest("INVALID_DATES", "The due date cannot be before the issue date");
        }
        if (r.companyId() != null && !companies.existsByIdAndOrganizationId(r.companyId(), organizationId)) {
            throw ApiException.badRequest("INVALID_COMPANY", "The selected company does not exist");
        }
        if (r.projectId() != null && !projects.existsByIdAndOrganizationId(r.projectId(), organizationId)) {
            throw ApiException.badRequest("INVALID_PROJECT", "The selected project does not exist");
        }
    }

    private void saveItems(UUID organizationId, UUID invoiceId, List<ItemRequest> requested) {
        List<InvoiceItem> rows = new ArrayList<>();
        int position = 1;
        for (ItemRequest item : requested) {
            rows.add(new InvoiceItem(organizationId, invoiceId, position++, item.description().trim(),
                    item.quantity().setScale(2, RoundingMode.HALF_UP),
                    item.unitPrice().setScale(2, RoundingMode.HALF_UP)));
        }
        items.saveAll(rows);
    }

    private BigDecimal totalOf(UUID organizationId, UUID invoiceId) {
        return items.findByOrganizationIdAndInvoiceIdInOrderByPositionAsc(organizationId, Set.of(invoiceId)).stream()
                .map(InvoiceService::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Line amount, rounded to cents; the invoice total is the sum of these, so lines always add up. */
    static BigDecimal amount(InvoiceItem item) {
        return item.getQuantity().multiply(item.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
    }

    private List<InvoiceView> toViews(UUID organizationId, Collection<Invoice> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<UUID> companyIds = list.stream().map(Invoice::getCompanyId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companies.findByOrganizationIdAndIdIn(organizationId, companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getName));
        Set<UUID> projectIds = list.stream().map(Invoice::getProjectId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> projectNames = projectIds.isEmpty() ? Map.of()
                : projects.findByOrganizationIdAndIdIn(organizationId, projectIds).stream()
                        .collect(Collectors.toMap(Project::getId, Project::getName));

        Map<UUID, List<InvoiceItem>> byInvoice = new HashMap<>();
        for (InvoiceItem item : items.findByOrganizationIdAndInvoiceIdInOrderByPositionAsc(
                organizationId, list.stream().map(Invoice::getId).toList())) {
            byInvoice.computeIfAbsent(item.getInvoiceId(), k -> new ArrayList<>()).add(item);
        }

        LocalDate today = LocalDate.now();
        return list.stream().map(i -> {
            List<InvoiceItem> rows = byInvoice.getOrDefault(i.getId(), List.of());
            List<ItemView> itemViews = rows.stream().map(it -> new ItemView(it.getDescription(), it.getQuantity(),
                    it.getUnitPrice(), amount(it))).toList();
            BigDecimal total = itemViews.stream().map(ItemView::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            boolean overdue = i.getStatus() == InvoiceStatus.SENT && i.getDueDate().isBefore(today);
            return new InvoiceView(i.getId(), i.getNumber(), i.getStatus(), overdue, i.getCompanyId(),
                    i.getCompanyId() == null ? null : companyNames.get(i.getCompanyId()), i.getProjectId(),
                    i.getProjectId() == null ? null : projectNames.get(i.getProjectId()), i.getIssueDate(),
                    i.getDueDate(), i.getNotes(), total, i.getPaidAt(), itemViews, i.isDemo(),
                    i.getCreatedAt(), i.getUpdatedAt());
        }).toList();
    }
}
