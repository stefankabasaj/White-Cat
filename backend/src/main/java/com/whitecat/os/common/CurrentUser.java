package com.whitecat.os.common;

import java.util.UUID;

/**
 * The authenticated caller, resolved on every request from the access token AND the database
 * (membership must currently exist), so removing a member takes effect immediately.
 * {@code organizationId} is the only tenant scope services are allowed to use.
 */
public record CurrentUser(UUID userId, UUID organizationId, Role role, String email, UUID credentialVersion) {

    public CurrentUser(UUID userId, UUID organizationId, Role role, String email) {
        this(userId, organizationId, role, email, null);
    }

    public boolean atLeast(Role required) {
        return role.atLeast(required);
    }
}
