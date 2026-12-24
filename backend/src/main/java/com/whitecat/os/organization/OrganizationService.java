package com.whitecat.os.organization;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import com.whitecat.os.common.Texts;
import java.util.Currency;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationService {

    private final OrganizationRepository organizations;
    private final MembershipRepository memberships;
    private final ApplicationEventPublisher events;
    private final AuditService audit;

    public OrganizationService(OrganizationRepository organizations, MembershipRepository memberships,
                               ApplicationEventPublisher events, AuditService audit) {
        this.organizations = organizations;
        this.memberships = memberships;
        this.events = events;
        this.audit = audit;
    }

    /** Creates the tenant, its OWNER membership, and lets other modules bootstrap their data. */
    @Transactional
    public Organization create(String name, UUID ownerUserId) {
        String slug;
        do {
            slug = Texts.slugWithSuffix(name);
        } while (organizations.existsBySlug(slug));

        Organization organization = organizations.save(new Organization(name.trim(), slug));
        memberships.save(new Membership(organization.getId(), ownerUserId, Role.OWNER));
        events.publishEvent(new OrganizationCreated(organization.getId(), ownerUserId));
        audit.record(organization.getId(), ownerUserId, "organization.created", "organization",
                organization.getId(), "Created organization " + organization.getName());
        return organization;
    }

    @Transactional(readOnly = true)
    public Organization get(UUID organizationId) {
        return organizations.findById(organizationId).orElseThrow(() -> ApiException.notFound("Organization"));
    }

    @Transactional
    public Organization update(CurrentUser actor, String name, String currency) {
        Organization organization = get(actor.organizationId());
        organization.setName(name.trim());
        if (currency != null) {
            try {
                Currency.getInstance(currency);
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("INVALID_CURRENCY", "Use a valid ISO 4217 currency code, such as USD or EUR");
            }
            organization.setCurrency(currency);
        }
        audit.record(organization.getId(), actor.userId(), "organization.updated", "organization",
                organization.getId(), "Updated organization settings");
        return organization;
    }
}
