package com.whitecat.os.auth;

import com.whitecat.os.common.CurrentUser;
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

    public MembershipPrincipalResolver(MembershipRepository memberships) {
        this.memberships = memberships;
    }

    @Override
    public Optional<CurrentUser> resolve(UUID userId, UUID organizationId) {
        return memberships.findEnabledPrincipal(userId, organizationId);
    }
}
