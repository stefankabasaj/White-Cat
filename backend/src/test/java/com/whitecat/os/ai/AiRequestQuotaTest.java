package com.whitecat.os.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.whitecat.os.common.ApiException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AiRequestQuotaTest {

    private final AiRequestQuota quota = new AiRequestQuota();

    @Test
    void includesPersistedUsageAndReleasesIdleOrganizations() {
        UUID org = UUID.randomUUID();
        quota.reserve(org, 2, () -> 1);
        ApiException error = assertThrows(ApiException.class, () -> quota.reserve(org, 2, () -> 1));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
        assertEquals(1, quota.activeOrganizations());

        quota.release(org);
        assertEquals(0, quota.activeOrganizations());
        assertThrows(ApiException.class, () -> quota.reserve(org, 2, () -> 2));
        assertEquals(0, quota.activeOrganizations());
    }

    @Test
    void organizationsHaveIndependentLimits() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        quota.reserve(first, 1, () -> 0);
        quota.reserve(second, 1, () -> 0);
        assertEquals(2, quota.activeOrganizations());
        quota.release(first);
        quota.release(second);
        assertEquals(0, quota.activeOrganizations());
    }

    @Test
    void concurrentReservationsCannotExceedTheLocalLimit() throws Exception {
        UUID org = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var attempts = IntStream.range(0, 8).mapToObj(i -> pool.submit(() -> {
                start.await();
                try {
                    quota.reserve(org, 2, () -> 0);
                    return true;
                } catch (ApiException e) {
                    assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
                    return false;
                }
            })).toList();
            start.countDown();
            int accepted = 0;
            for (var attempt : attempts) {
                if (attempt.get(5, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }
            assertEquals(2, accepted);
        }
        quota.release(org);
        quota.release(org);
        assertEquals(0, quota.activeOrganizations());
    }
}
