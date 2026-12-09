package com.whitecat.os.auth;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.security.PrincipalResolver;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Resolves the caller from the database on every request. The role is NOT taken from the token,
 * so demoting or removing a member, or disabling a user, takes effect on their very next request.
 */
@Component
public class MembershipPrincipalResolver implements PrincipalResolver {

    private final MembershipRepository memberships;
    private final UserRepository users;

    public MembershipPrincipalResolver(MembershipRepository memberships, UserRepository users) {
        this.memberships = memberships;
        this.users = users;
    }

    @Override
    public Optional<CurrentUser> resolve(UUID userId, UUID organizationId) {
        return memberships.findByUserIdAndOrganizationId(userId, organizationId)
                .flatMap(membership -> users.findById(userId)
                        .filter(User::isEnabled)
                        .map(user -> new CurrentUser(user.getId(), organizationId, membership.getRole(),
                                user.getEmail())));
    }
}
