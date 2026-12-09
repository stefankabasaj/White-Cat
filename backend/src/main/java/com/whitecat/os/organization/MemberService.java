package com.whitecat.os.organization;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {

    private final MembershipRepository memberships;
    private final UserRepository users;
    private final AuditService audit;
    private final OrganizationRepository organizations;

    public MemberService(MembershipRepository memberships, UserRepository users, AuditService audit,
                         OrganizationRepository organizations) {
        this.memberships = memberships;
        this.users = users;
        this.audit = audit;
        this.organizations = organizations;
    }

    @Transactional(readOnly = true)
    public List<MemberView> list(UUID organizationId) {
        return memberships.findMembers(organizationId);
    }

    @Transactional
    public MemberView changeRole(CurrentUser actor, UUID targetUserId, Role newRole) {
        requireAdmin(actor);
        organizations.lockMembershipChanges(actor.organizationId());
        Role currentRole = find(actor.organizationId(), actor.userId()).getRole();
        Membership target = find(actor.organizationId(), targetUserId);
        if (!currentRole.atLeast(Role.ADMIN) || !currentRole.atLeast(target.getRole()) || !currentRole.atLeast(newRole)) {
            throw ApiException.forbidden("You cannot assign or change a role above your own");
        }
        if (target.getRole() == Role.OWNER && newRole != Role.OWNER && isLastOwner(actor.organizationId())) {
            throw ApiException.conflict("LAST_OWNER", "An organization must keep at least one owner");
        }
        Role previous = target.getRole();
        target.setRole(newRole);
        User user = users.findById(targetUserId).orElseThrow(() -> ApiException.notFound("User"));
        audit.record(actor.organizationId(), actor.userId(), "member.role_changed", "user", targetUserId,
                user.getFullName() + ": " + previous + " -> " + newRole);
        return new MemberView(user.getId(), user.getEmail(), user.getFullName(), newRole, target.getCreatedAt());
    }

    /** Admins remove others; any member may remove themselves (leave the organization). */
    @Transactional
    public void remove(CurrentUser actor, UUID targetUserId) {
        boolean self = actor.userId().equals(targetUserId);
        if (!self) {
            requireAdmin(actor);
        }
        organizations.lockMembershipChanges(actor.organizationId());
        Membership target = find(actor.organizationId(), targetUserId);
        Role currentRole = find(actor.organizationId(), actor.userId()).getRole();
        if (!self && (!currentRole.atLeast(Role.ADMIN) || !currentRole.atLeast(target.getRole()))) {
            throw ApiException.forbidden("You cannot remove a member with a higher role than yours");
        }
        if (target.getRole() == Role.OWNER && isLastOwner(actor.organizationId())) {
            throw ApiException.conflict("LAST_OWNER", "An organization must keep at least one owner");
        }
        String name = users.findById(targetUserId).map(User::getFullName).orElse("member");
        memberships.delete(target);
        audit.record(actor.organizationId(), actor.userId(), self ? "member.left" : "member.removed",
                "user", targetUserId, (self ? name + " left the organization" : "Removed " + name));
    }

    private Membership find(UUID organizationId, UUID userId) {
        return memberships.findByUserIdAndOrganizationId(userId, organizationId)
                .orElseThrow(() -> ApiException.notFound("Member"));
    }

    private boolean isLastOwner(UUID organizationId) {
        return memberships.countByOrganizationIdAndRole(organizationId, Role.OWNER) <= 1;
    }

    private static void requireAdmin(CurrentUser actor) {
        if (!actor.atLeast(Role.ADMIN)) {
            throw ApiException.forbidden("Only admins can manage members");
        }
    }
}
