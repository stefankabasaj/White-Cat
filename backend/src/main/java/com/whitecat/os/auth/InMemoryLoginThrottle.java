package com.whitecat.os.auth;

import com.whitecat.os.common.ApiException;
import com.whitecat.os.config.AppProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Single-instance throttle. Use the Redis implementation when running more than one backend instance. */
@Component
@ConditionalOnProperty(prefix = "app.throttle", name = "mode", havingValue = "memory", matchIfMissing = true)
public class InMemoryLoginThrottle implements LoginThrottle {

    private static final int PURGE_THRESHOLD = 10_000;

    private record Window(int failures, Instant start) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final Duration window;

    public InMemoryLoginThrottle(AppProperties properties) {
        this.maxAttempts = properties.throttle().maxAttempts();
        this.window = properties.throttle().window();
    }

    @Override
    public int maxAttempts() {
        return maxAttempts;
    }

    @Override
    public void check(String key, int limit) {
        Window current = windows.get(key);
        if (current != null && !expired(current, Instant.now()) && current.failures() >= limit) {
            throw ApiException.tooManyRequests("Too many failed attempts. Please try again later.");
        }
    }

    @Override
    public void recordFailure(String key) {
        Instant now = Instant.now();
        windows.compute(key, (k, current) -> (current == null || expired(current, now))
                ? new Window(1, now)
                : new Window(current.failures() + 1, current.start()));
        if (windows.size() > PURGE_THRESHOLD) {
            windows.entrySet().removeIf(e -> expired(e.getValue(), now));
        }
    }

    @Override
    public void reset(String key) {
        windows.remove(key);
    }

    private boolean expired(Window w, Instant now) {
        return w.start().plus(window).isBefore(now);
    }
}
