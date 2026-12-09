package com.whitecat.os.organization;

import java.util.UUID;

/**
 * Published (synchronously, inside the creating transaction) when an organization is created.
 * Other modules subscribe to bootstrap their own data (default pipeline, free subscription)
 * without the organization module depending on them.
 */
public record OrganizationCreated(UUID organizationId, UUID ownerUserId) {
}
