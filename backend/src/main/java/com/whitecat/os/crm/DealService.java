package com.whitecat.os.crm;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.crm.CrmDtos.BoardColumn;
import com.whitecat.os.crm.CrmDtos.DealRequest;
import com.whitecat.os.crm.CrmDtos.DealView;
import com.whitecat.os.crm.CrmDtos.StageView;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.MembershipRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DealService {

    private static final Map<String, String> SORTS = Map.of(
            "title", "title", "amount", "amount", "expectedCloseDate", "expectedCloseDate",
            "createdAt", "createdAt", "updatedAt", "updatedAt");
    private static final int BOARD_OPEN_LIMIT = 200;
    private static final int BOARD_CLOSED_LIMIT = 50;

    private final DealRepository deals;
    private final PipelineStageRepository stages;
    private final CompanyRepository companies;
    private final ContactRepository contacts;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final AuditService audit;

    public DealService(DealRepository deals, PipelineStageRepository stages, CompanyRepository companies,
                       ContactRepository contacts, MembershipRepository memberships, UserRepository users,
                       AuditService audit) {
        this.deals = deals;
        this.stages = stages;
        this.companies = companies;
        this.contacts = contacts;
        this.memberships = memberships;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<DealView> list(UUID organizationId, String q, UUID stageId, UUID companyId,
                                       StageKind status, UUID ownerId,
                                       int page, int size, String sort, String dir) {
        Specification<Deal> spec = Specification.where(Specs.<Deal>organization(organizationId))
                .and(Specs.<Deal>containsAny(q, "title"))
                .and(Specs.<Deal>equal("stageId", stageId))
                .and(Specs.<Deal>equal("companyId", companyId))
                .and(Specs.<Deal>equal("ownerId", ownerId));
        if (status != null) {
            List<UUID> stageIds = stages.findByOrganizationIdAndKind(organizationId, status).stream()
                    .map(PipelineStage::getId).toList();
            Specification<Deal> byStatus = stageIds.isEmpty()
                    ? (root, query, cb) -> cb.disjunction()
                    : Specs.<Deal>in("stageId", stageIds);
            spec = spec.and(byStatus);
        }
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "updatedAt", Sort.Direction.DESC);
        Page<Deal> result = deals.findAll(spec, pageable);
        return PageResponse.of(result).mapItems(toViews(organizationId, result.getContent()));
    }

    @Transactional(readOnly = true)
    public DealView get(UUID organizationId, UUID id) {
        Deal deal = require(organizationId, id);
        return toViews(organizationId, List.of(deal)).get(0);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<BoardColumn> board(UUID organizationId) {
        List<PipelineStage> orderedStages = stages.findByOrganizationIdOrderByPositionAsc(organizationId);
        Map<UUID, StageTotals> totals = deals.totalsByStage(organizationId).stream()
                .collect(Collectors.toMap(StageTotals::stageId, Function.identity()));

        Map<UUID, List<Deal>> dealsByStage = new HashMap<>();
        List<Deal> all = new ArrayList<>();
        for (PipelineStage stage : orderedStages) {
            int limit = stage.getKind() == StageKind.OPEN ? BOARD_OPEN_LIMIT : BOARD_CLOSED_LIMIT;
            Pageable pageable = PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by("id")));
            List<Deal> stageDeals = deals.findByOrganizationIdAndStageId(organizationId, stage.getId(), pageable);
            dealsByStage.put(stage.getId(), stageDeals);
            all.addAll(stageDeals);
        }
        Map<UUID, DealView> viewsById = toViews(organizationId, all).stream()
                .collect(Collectors.toMap(DealView::id, Function.identity()));

        List<BoardColumn> columns = new ArrayList<>();
        for (PipelineStage stage : orderedStages) {
            StageTotals t = totals.get(stage.getId());
            long count = t == null || t.count() == null ? 0 : t.count();
            BigDecimal total = t == null || t.total() == null ? BigDecimal.ZERO : t.total();
            List<DealView> stageViews = dealsByStage.get(stage.getId()).stream()
                    .map(d -> viewsById.get(d.getId())).toList();
            columns.add(new BoardColumn(StageView.from(stage), count, total, stageViews));
        }
        return columns;
    }

    @Transactional
    public DealView create(CurrentUser actor, DealRequest request) {
        UUID orgId = actor.organizationId();
        PipelineStage stage = requireStage(orgId, request.stageId());
        validateReferences(orgId, request.companyId(), request.contactId(), request.ownerId());
        Deal deal = new Deal(orgId, actor.userId(), false);
        applyRequest(deal, request);
        deal.setStageId(stage.getId());
        deal.setClosedAt(stage.getKind() == StageKind.OPEN ? null : Instant.now());
        deals.save(deal);
        audit.record(orgId, actor.userId(), "deal.created", "deal", deal.getId(),
                "Created deal " + deal.getTitle());
        return toViews(orgId, List.of(deal)).get(0);
    }

    @Transactional
    public DealView update(CurrentUser actor, UUID id, DealRequest request) {
        UUID orgId = actor.organizationId();
        Deal deal = requireForUpdate(orgId, id);
        PipelineStage stage = requireStage(orgId, request.stageId());
        validateReferences(orgId, request.companyId(), request.contactId(), request.ownerId());
        applyRequest(deal, request);
        boolean stageChanged = !stage.getId().equals(deal.getStageId());
        if (stageChanged) {
            applyStage(deal, stage);
        }
        audit.record(orgId, actor.userId(), "deal.updated", "deal", deal.getId(),
                "Updated deal " + deal.getTitle());
        return toViews(orgId, List.of(deal)).get(0);
    }

    @Transactional
    public DealView moveToStage(CurrentUser actor, UUID id, UUID stageId) {
        UUID orgId = actor.organizationId();
        Deal deal = requireForUpdate(orgId, id);
        PipelineStage stage = requireStage(orgId, stageId);
        if (!stage.getId().equals(deal.getStageId())) {
            applyStage(deal, stage);
            audit.record(orgId, actor.userId(), "deal.stage_changed", "deal", deal.getId(),
                    deal.getTitle() + " moved to " + stage.getName());
        }
        return toViews(orgId, List.of(deal)).get(0);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Deal deal = requireForUpdate(actor.organizationId(), id);
        deals.delete(deal);
        audit.record(actor.organizationId(), actor.userId(), "deal.deleted", "deal", id,
                "Deleted deal " + deal.getTitle());
    }

    // ---- helpers ----

    /** Terminal stages stamp closed_at; moving back to an open stage reopens the deal. */
    private static void applyStage(Deal deal, PipelineStage stage) {
        deal.setStageId(stage.getId());
        deal.setClosedAt(stage.getKind() == StageKind.OPEN ? null : Instant.now());
    }

    private Deal requireForUpdate(UUID organizationId, UUID id) {
        return deals.findForUpdate(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Deal"));
    }

    private Deal require(UUID organizationId, UUID id) {
        return deals.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Deal"));
    }

    private PipelineStage requireStage(UUID organizationId, UUID stageId) {
        return stages.findByIdAndOrganizationId(stageId, organizationId)
                .orElseThrow(() -> ApiException.badRequest("INVALID_STAGE", "The selected stage does not exist"));
    }

    private void validateReferences(UUID organizationId, UUID companyId, UUID contactId, UUID ownerId) {
        if (companyId != null && !companies.existsByIdAndOrganizationId(companyId, organizationId)) {
            throw ApiException.badRequest("INVALID_COMPANY", "The selected company does not exist");
        }
        if (contactId != null && !contacts.existsByIdAndOrganizationId(contactId, organizationId)) {
            throw ApiException.badRequest("INVALID_CONTACT", "The selected contact does not exist");
        }
        if (ownerId != null && !memberships.existsByUserIdAndOrganizationId(ownerId, organizationId)) {
            throw ApiException.badRequest("INVALID_OWNER", "The selected owner is not a member of this organization");
        }
    }

    private static void applyRequest(Deal deal, DealRequest r) {
        deal.apply(r.title().trim(), r.companyId(), r.contactId(), r.amount().setScale(2, RoundingMode.HALF_UP),
                r.expectedCloseDate(), r.ownerId(), Texts.trimToNull(r.notes()));
    }

    /** Resolves display names with a handful of batched, tenant-scoped queries (no N+1). */
    private List<DealView> toViews(UUID organizationId, List<Deal> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        Map<UUID, PipelineStage> stageById = stages.findByOrganizationIdOrderByPositionAsc(organizationId)
                .stream().collect(Collectors.toMap(PipelineStage::getId, Function.identity()));

        Set<UUID> companyIds = items.stream().map(Deal::getCompanyId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> companyNames = companyIds.isEmpty() ? Map.of()
                : companies.findByOrganizationIdAndIdIn(organizationId, companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getName));

        Set<UUID> contactIds = items.stream().map(Deal::getContactId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> contactNames = contactIds.isEmpty() ? Map.of()
                : contacts.findByOrganizationIdAndIdIn(organizationId, contactIds).stream()
                        .collect(Collectors.toMap(Contact::getId, c -> c.getFirstName() + " " + c.getLastName()));

        Set<UUID> ownerIds = items.stream().map(Deal::getOwnerId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> ownerNames = ownerIds.isEmpty() ? Map.of()
                : users.findAllById(ownerIds).stream()
                        .collect(Collectors.toMap(User::getId, User::getFullName));

        return items.stream().map(d -> {
            PipelineStage stage = stageById.get(d.getStageId());
            return new DealView(d.getId(), d.getTitle(),
                    d.getCompanyId(), d.getCompanyId() == null ? null : companyNames.get(d.getCompanyId()),
                    d.getContactId(), d.getContactId() == null ? null : contactNames.get(d.getContactId()),
                    d.getStageId(), stage == null ? null : stage.getName(),
                    stage == null ? null : stage.getKind(),
                    d.getAmount(), d.getExpectedCloseDate(), d.getClosedAt(),
                    d.getOwnerId(), d.getOwnerId() == null ? null : ownerNames.get(d.getOwnerId()),
                    d.getNotes(), d.isDemo(), d.getCreatedAt(), d.getUpdatedAt());
        }).toList();
    }
}
