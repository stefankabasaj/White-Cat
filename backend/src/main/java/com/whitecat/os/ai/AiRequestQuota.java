package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/** Tracks in-flight requests in this API instance, alongside persisted usage. */
final class AiRequestQuota {

    private final ConcurrentHashMap<UUID, Integer> active = new ConcurrentHashMap<>();

    void reserve(UUID organizationId, int limit, LongSupplier used) {
        active.compute(organizationId, (id, count) -> {
            int running = count == null ? 0 : count;
            if (used.getAsLong() + running >= limit) {
                throw ApiException.tooManyRequests("This organization has used its "
                        + limit + " AI requests for this month");
            }
            return running + 1;
        });
    }

    void release(UUID organizationId) {
        active.computeIfPresent(organizationId, (id, count) -> count == 1 ? null : count - 1);
    }

    int activeOrganizations() {
        return active.size();
    }
}
