package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Per-instance admission control. Reject excess work rather than queueing request threads. */
@Component
public class AiConcurrencyLimiter {

    private final Semaphore permits;

    public AiConcurrencyLimiter(@Value("${app.ai.max-concurrent-requests:4}") int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("AI concurrency limit must be positive");
        }
        permits = new Semaphore(limit);
    }

    public <T> T execute(Supplier<T> work) {
        if (!permits.tryAcquire()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_BUSY",
                    "The AI workspace is busy. Please try again shortly.");
        }
        try {
            return work.get();
        } finally {
            permits.release();
        }
    }
}
