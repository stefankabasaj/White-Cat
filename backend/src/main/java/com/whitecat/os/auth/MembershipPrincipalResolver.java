package com.whitecat.os.auth;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.security.PrincipalResolver;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Resolves the caller from the database on every request. The role is NOT taken from the token,
 * so new requests use the current role, membership and account status. In-flight requests are not revoked.
 */
@Component
public class MembershipPrincipalResolver implements PrincipalResolver {

    private final MembershipRepository memberships;

    public MembershipPrincipalResolver(MembershipRepository memberships) {
        this.memberships = memberships;
    }

    @Override
    public Optional<CurrentUser> resolve(UUID userId, UUID organizationId, UUID credentialVersion) {
        return memberships.findEnabledPrincipal(userId, organizationId)
                .filter(principal -> principal.credentialVersion().equals(credentialVersion));
    }
}
