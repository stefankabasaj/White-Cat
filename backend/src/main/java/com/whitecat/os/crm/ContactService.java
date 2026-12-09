package com.whitecat.os.crm;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.common.Paging;
import com.whitecat.os.common.Specs;
import com.whitecat.os.common.Texts;
import com.whitecat.os.crm.CrmDtos.ContactRequest;
import com.whitecat.os.crm.CrmDtos.ContactView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContactService {

    private static final Map<String, String> SORTS = Map.of(
            "lastName", "lastName", "firstName", "firstName", "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final ContactRepository contacts;
    private final CompanyRepository companies;
    private final AuditService audit;

    public ContactService(ContactRepository contacts, CompanyRepository companies, AuditService audit) {
        this.contacts = contacts;
        this.companies = companies;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<ContactView> list(UUID organizationId, String q, UUID companyId,
                                          int page, int size, String sort, String dir) {
        Specification<Contact> spec = Specification.where(Specs.<Contact>organization(organizationId))
                .and(Specs.<Contact>containsAny(q, "firstName", "lastName", "email", "jobTitle"))
                .and(Specs.<Contact>equal("companyId", companyId));
        Pageable pageable = Paging.pageable(page, size, sort, dir, SORTS, "lastName", Sort.Direction.ASC);
        Page<Contact> result = contacts.findAll(spec, pageable);
        Map<UUID, String> companyNames = companyNames(organizationId, result.getContent());
        return PageResponse.of(result, c -> view(c, companyNames));
    }

    @Transactional(readOnly = true)
    public ContactView get(UUID organizationId, UUID id) {
        Contact contact = require(organizationId, id);
        return view(contact, companyNames(organizationId, List.of(contact)));
    }

    @Transactional
    public ContactView create(CurrentUser actor, ContactRequest request) {
        validateCompany(actor.organizationId(), request.companyId());
        Contact contact = new Contact(actor.organizationId(), actor.userId(), false);
        applyRequest(contact, request);
        contacts.save(contact);
        audit.record(actor.organizationId(), actor.userId(), "contact.created", "contact", contact.getId(),
                "Created contact " + fullName(contact));
        return view(contact, companyNames(actor.organizationId(), List.of(contact)));
    }

    @Transactional
    public ContactView update(CurrentUser actor, UUID id, ContactRequest request) {
        Contact contact = require(actor.organizationId(), id);
        validateCompany(actor.organizationId(), request.companyId());
        applyRequest(contact, request);
        audit.record(actor.organizationId(), actor.userId(), "contact.updated", "contact", contact.getId(),
                "Updated contact " + fullName(contact));
        return view(contact, companyNames(actor.organizationId(), List.of(contact)));
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        Contact contact = require(actor.organizationId(), id);
        contacts.delete(contact);
        audit.record(actor.organizationId(), actor.userId(), "contact.deleted", "contact", id,
                "Deleted contact " + fullName(contact));
    }

    private Contact require(UUID organizationId, UUID id) {
        return contacts.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> ApiException.notFound("Contact"));
    }

    private void validateCompany(UUID organizationId, UUID companyId) {
        if (companyId != null && !companies.existsByIdAndOrganizationId(companyId, organizationId)) {
            throw ApiException.badRequest("INVALID_COMPANY", "The selected company does not exist");
        }
    }

    private Map<UUID, String> companyNames(UUID organizationId, List<Contact> items) {
        Set<UUID> ids = items.stream().map(Contact::getCompanyId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        return companies.findByOrganizationIdAndIdIn(organizationId, ids).stream()
                .collect(Collectors.toMap(Company::getId, Company::getName));
    }

    private static ContactView view(Contact c, Map<UUID, String> companyNames) {
        return new ContactView(c.getId(), c.getCompanyId(),
                c.getCompanyId() == null ? null : companyNames.get(c.getCompanyId()),
                c.getFirstName(), c.getLastName(), c.getEmail(), c.getPhone(), c.getJobTitle(), c.getNotes(),
                c.isDemo(), c.getCreatedAt(), c.getUpdatedAt());
    }

    private static String fullName(Contact c) {
        return c.getFirstName() + " " + c.getLastName();
    }

    private static void applyRequest(Contact contact, ContactRequest r) {
        contact.apply(r.companyId(), r.firstName().trim(), r.lastName().trim(),
                Texts.normalizeEmail(Texts.trimToNull(r.email())), Texts.trimToNull(r.phone()),
                Texts.trimToNull(r.jobTitle()), Texts.trimToNull(r.notes()));
    }
}
