package com.whitecat.os.security;

import com.whitecat.os.common.CurrentUser;
import java.util.Optional;
import java.util.UUID;

/**
 * Port implemented by the auth module. Keeps the security package free of any dependency on the
 * identity/organization modules (no package cycles in the modular monolith).
 */
public interface PrincipalResolver {

    /** Empty for disabled users, missing memberships or obsolete credential versions. */
    Optional<CurrentUser> resolve(UUID userId, UUID organizationId, UUID credentialVersion);
}
