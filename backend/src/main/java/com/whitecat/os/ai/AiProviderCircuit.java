package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.time.Duration;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Instance-local circuit breaker. No automatic retries of billable provider calls. */
@Component
public class AiProviderCircuit {

    private final int threshold;
    private final long cooldownNanos;
    private final LongSupplier ticker;
    private int failures;
    private long generation;
    private long openedAt;
    private boolean open;
    private boolean probing;

    @Autowired
    public AiProviderCircuit(
            @Value("${app.ai.circuit-failure-threshold:3}") int threshold,
            @Value("${app.ai.circuit-cooldown:30s}") Duration cooldown) {
        this(threshold, cooldown, System::nanoTime);
    }

    AiProviderCircuit(int threshold, Duration cooldown, LongSupplier ticker) {
        if (threshold < 1 || cooldown.isZero() || cooldown.isNegative()) {
            throw new IllegalArgumentException("AI circuit settings must be positive");
        }
        this.threshold = threshold;
        this.cooldownNanos = cooldown.toNanos();
        this.ticker = ticker;
    }

    private record Ticket(long generation, boolean probe) {}
    private enum Result { SUCCESS, PROVIDER_FAILURE, OTHER_FAILURE }

    public <T> T execute(Supplier<T> work) {
        Ticket ticket = admit();
        Result result = Result.OTHER_FAILURE;
        try {
            T value = work.get();
            result = Result.SUCCESS;
            return value;
        } catch (ApiException ex) {
            if ("AI_UPSTREAM_ERROR".equals(ex.getCode())) {
                result = Result.PROVIDER_FAILURE;
            }
            throw ex;
        } finally {
            finish(ticket, result);
        }
    }

    private synchronized Ticket admit() {
        if (!open) {
            return new Ticket(generation, false);
        }
        if (probing || ticker.getAsLong() - openedAt < cooldownNanos) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_PROVIDER_UNAVAILABLE",
                    "The AI provider is temporarily unavailable. Please try again shortly.");
        }
        probing = true;
        return new Ticket(generation, true);
    }

    private synchronized void finish(Ticket ticket, Result result) {
        // Completions from before a circuit transition cannot change its new state.
        if (ticket.generation() != generation) {
            return;
        }
        if (ticket.probe()) {
            probing = false;
            if (result == Result.SUCCESS) {
                open = false;
                failures = 0;
                generation++;
            } else if (result == Result.PROVIDER_FAILURE) {
                openedAt = ticker.getAsLong();
                generation++;
            }
            // A quota or authorization rejection did not test the provider.
            return;
        }
        if (result == Result.SUCCESS) {
            failures = 0;
        } else if (result == Result.PROVIDER_FAILURE && ++failures >= threshold) {
            open = true;
            openedAt = ticker.getAsLong();
            generation++;
        }
    }
}
