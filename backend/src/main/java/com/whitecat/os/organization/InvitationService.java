package com.whitecat.os.organization;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import com.whitecat.os.common.Texts;
import com.whitecat.os.config.AppProperties;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.OrganizationDtos.CreatedInvitation;
import com.whitecat.os.organization.OrganizationDtos.InvitationLookup;
import com.whitecat.os.organization.OrganizationDtos.InvitationView;
import com.whitecat.os.security.Tokens;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvitationService {

    private static final Duration TTL = Duration.ofDays(7);

    private final InvitationRepository invitations;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final SeatLimitProvider seatLimits;
    private final AuditService audit;
    private final AppProperties properties;

    public InvitationService(InvitationRepository invitations, MembershipRepository memberships,
                             OrganizationRepository organizations, UserRepository users,
                             SeatLimitProvider seatLimits, AuditService audit, AppProperties properties) {
        this.invitations = invitations;
        this.memberships = memberships;
        this.organizations = organizations;
        this.users = users;
        this.seatLimits = seatLimits;
        this.audit = audit;
        this.properties = properties;
    }

    @Transactional
    public CreatedInvitation create(CurrentUser actor, String rawEmail, Role role) {
        if (!actor.atLeast(Role.ADMIN)) {
            throw ApiException.forbidden("Only admins can invite people");
        }
        if (role == Role.OWNER) {
            throw ApiException.badRequest("INVALID_ROLE",
                    "Owners cannot be invited. Invite as admin, then promote the member.");
        }
        if (!actor.role().atLeast(role)) {
            throw ApiException.forbidden("You cannot invite someone with a role above your own");
        }
        final UUID orgId = actor.organizationId();
        organizations.lockMembershipChanges(orgId);
        Role currentRole = requireCurrentAdmin(actor);
        if (!currentRole.atLeast(role)) {
            throw ApiException.forbidden("You cannot invite someone with a role above your own");
        }
        final String email = Texts.normalizeEmail(rawEmail);
        final Instant now = Instant.now();

        users.findByEmail(email).ifPresent(user -> {
            if (memberships.existsByUserIdAndOrganizationId(user.getId(), orgId)) {
                throw ApiException.conflict("ALREADY_MEMBER", "This person is already a member");
            }
        });

        invitations.findByOrganizationIdAndEmailAndAcceptedAtIsNullAndRevokedAtIsNull(orgId, email)
                .ifPresent(existing -> {
                    if (existing.status(now) == Invitation.Status.PENDING) {
                        throw ApiException.conflict("INVITATION_EXISTS",
                                "A pending invitation for this email already exists");
                    }
                    // an expired, never-accepted invite is replaced by the new one
                    existing.revoke(now);
                    invitations.saveAndFlush(existing);
                });

        long used = memberships.countByOrganizationId(orgId) + invitations.countPending(orgId, now);
        if (used >= seatLimits.seatLimit(orgId)) {
            throw ApiException.planLimit("Your plan's seat limit has been reached. Upgrade to add more people.");
        }

        String token = Tokens.newOpaqueToken();
        Invitation invitation = invitations.save(
                new Invitation(orgId, email, role, Tokens.sha256Hex(token), actor.userId(), now.plus(TTL)));
        audit.record(orgId, actor.userId(), "invitation.created", "invitation", invitation.getId(),
                "Invited " + email + " as " + role);

        String acceptUrl = properties.frontendBaseUrl() + "/accept-invitation?token=" + token;
        return new CreatedInvitation(InvitationView.from(invitation, now), acceptUrl);
    }

    @Transactional(readOnly = true)
    public List<InvitationView> listOpen(UUID organizationId) {
        Instant now = Instant.now();
        return invitations
                .findByOrganizationIdAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(organizationId)
                .stream().map(i -> InvitationView.from(i, now)).toList();
    }

    @Transactional
    public void revoke(CurrentUser actor, UUID invitationId) {
        if (!actor.atLeast(Role.ADMIN)) {
            throw ApiException.forbidden("Only admins can revoke invitations");
        }
        organizations.lockMembershipChanges(actor.organizationId());
        requireCurrentAdmin(actor);
        Invitation invitation = invitations.findByIdAndOrganizationId(invitationId, actor.organizationId())
                .orElseThrow(() -> ApiException.notFound("Invitation"));
        Instant now = Instant.now();
        if (invitation.status(now) == Invitation.Status.ACCEPTED) {
            throw ApiException.conflict("INVITATION_ACCEPTED", "This invitation has already been accepted");
        }
        if (invitation.status(now) == Invitation.Status.REVOKED) return;
        invitation.revoke(now);
        audit.record(actor.organizationId(), actor.userId(), "invitation.revoked", "invitation",
                invitation.getId(), "Revoked invitation for " + invitation.getEmail());
    }

    /** Public lookup so the accept page can show who invited the visitor. Reveals nothing for bad tokens. */
    @Transactional(readOnly = true)
    public InvitationLookup lookup(String rawToken) {
        Invitation invitation = requirePending(rawToken);
        String orgName = organizations.findById(invitation.getOrganizationId())
                .map(Organization::getName).orElseThrow(() -> ApiException.notFound("Invitation"));
        return new InvitationLookup(orgName, invitation.getEmail(), invitation.getRole(),
                users.existsByEmail(invitation.getEmail()));
    }

    /** Returns the invitation if the token is valid and still pending; 404 unknown, 410 no longer valid. */
    @Transactional(readOnly = true)
    public Invitation requirePending(String rawToken) {
        Invitation invitation = invitations.findByTokenHash(Tokens.sha256Hex(rawToken))
                .orElseThrow(() -> ApiException.notFound("Invitation"));
        if (invitation.status(Instant.now()) != Invitation.Status.PENDING) {
            throw ApiException.gone("INVITATION_INVALID", "This invitation has expired or is no longer valid");
        }
        return invitation;
    }

    /** Consumes a pending invitation for an authenticated-by-password user. Call inside a transaction. */
    @Transactional
    public Membership accept(Invitation invitation, UUID userId) {
        UUID orgId = invitation.getOrganizationId();
        organizations.lockMembershipChanges(orgId);
        if (memberships.existsByUserIdAndOrganizationId(userId, orgId)) {
            throw ApiException.conflict("ALREADY_MEMBER", "You are already a member of this organization");
        }
        if (memberships.countByOrganizationId(orgId) >= seatLimits.seatLimit(orgId)) {
            throw ApiException.planLimit("This organization has reached its plan's seat limit");
        }
        if (invitations.acceptIfPending(invitation.getId(), orgId, Instant.now()) == 0) {
            throw ApiException.gone("INVITATION_INVALID", "This invitation has expired or is no longer valid");
        }
        Membership membership = memberships.save(new Membership(orgId, userId, invitation.getRole()));
        audit.record(orgId, userId, "invitation.accepted", "invitation", invitation.getId(),
                invitation.getEmail() + " joined as " + invitation.getRole());
        return membership;
    }
    private Role requireCurrentAdmin(CurrentUser actor) {
        return memberships.findByUserIdAndOrganizationId(actor.userId(), actor.organizationId())
                .map(Membership::getRole)
                .filter(role -> role.atLeast(Role.ADMIN))
                .orElseThrow(() -> ApiException.forbidden("Only admins can manage invitations"));
    }
}
