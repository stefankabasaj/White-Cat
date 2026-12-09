package com.whitecat.os.crm;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.crm.CrmDtos.CompanyRequest;
import com.whitecat.os.crm.CrmDtos.CompanyView;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private static final Map<String, String> SORTS = Map.of(
            "name", "name", "type", "type", "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final CompanyRepository companies;
    private final AuditService audit;

    public CompanyService(CompanyRepository companies, AuditService audit) {
        this.companies = companies;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<CompanyView> list(UUID organizationId, String q, CompanyType type,
                                          int page, int size, String sort, String dir) {
        Specification<Company> spec = Specification.where(Specs.<Company>organization(organizationId))
                .and(Specs.<Company>containsAny(q, "name", "industry", "email", "website"))
                .and(Specs.<Company>equal("type", type));
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "name", Sort.Direction.ASC);
        return PageResponse.of(companies.findAll(spec, pageable), CompanyView::from);
    }

    @Transactional(readOnly = true)
    public CompanyView get(UUID organizationId, UUID id) {
        return CompanyView.from(require(organizationId, id));
    }

    @Transactional
    public CompanyView create(CurrentUser actor, CompanyRequest request) {
        Company company = new Company(actor.organizationId(), actor.userId(), false);
        applyRequest(company, request);
        companies.save(company);
        audit.record(actor.organizationId(), actor.userId(), "company.created", "company", company.getId(),
                "Created company " + company.getName());
        return CompanyView.from(company);
    }

    @Transactional
    public CompanyView update(CurrentUser actor, UUID id, CompanyRequest request) {
        Company company = require(actor.organizationId(), id);
        applyRequest(company, request);
        audit.record(actor.organizationId(), actor.userId(), "company.updated", "company", company.getId(),
                "Updated company " + company.getName());
        return CompanyView.from(company);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Company company = require(actor.organizationId(), id);
        companies.delete(company);
        audit.record(actor.organizationId(), actor.userId(), "company.deleted", "company", id,
                "Deleted company " + company.getName());
    }

    private Company require(UUID organizationId, UUID id) {
        return companies.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Company"));
    }

    private static void applyRequest(Company company, CompanyRequest r) {
        company.apply(r.name().trim(), r.type(), Texts.trimToNull(r.website()), Texts.trimToNull(r.industry()),
                Texts.normalizeEmail(Texts.trimToNull(r.email())), Texts.trimToNull(r.phone()),
                Texts.trimToNull(r.notes()));
    }
}
