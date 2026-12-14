package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiProviderCircuitTest {

    private final AtomicLong clock = new AtomicLong();
    private final AiProviderCircuit circuit = new AiProviderCircuit(2, Duration.ofSeconds(30), clock::get);

    private void failProvider() {
        assertThatThrownBy(() -> circuit.execute(() -> {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_UPSTREAM_ERROR", "Provider failed");
        })).isInstanceOfSatisfying(ApiException.class, e ->
                assertThat(e.getCode()).isEqualTo("AI_UPSTREAM_ERROR"));
    }

    private void assertOpen() {
        assertThatThrownBy(() -> circuit.execute(() -> {
            throw new AssertionError("Open circuit must not execute work");
        })).isInstanceOfSatisfying(ApiException.class, e ->
                assertThat(e.getCode()).isEqualTo("AI_PROVIDER_UNAVAILABLE"));
    }

    @Test
    void opensAndAdmitsOnlyOneRecoveryProbe() {
        failProvider();
        failProvider();
        assertOpen();
        clock.addAndGet(Duration.ofSeconds(30).toNanos());
        assertThat(circuit.execute(() -> {
            assertOpen();
            return "recovered";
        })).isEqualTo("recovered");
        assertThat(circuit.execute(() -> "normal")).isEqualTo("normal");
    }

    @Test
    void failedProbeRestartsCooldown() {
        failProvider();
        failProvider();
        clock.addAndGet(Duration.ofSeconds(30).toNanos());
        failProvider();
        assertOpen();
        clock.addAndGet(Duration.ofSeconds(30).toNanos());
        assertThat(circuit.execute(() -> "recovered")).isEqualTo("recovered");
    }

    @Test
    void businessFailuresDoNotOpenCircuit() {
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> circuit.execute(() -> {
                throw ApiException.tooManyRequests("Quota exhausted");
            })).isInstanceOf(ApiException.class);
        }
        assertThat(circuit.execute(() -> "available")).isEqualTo("available");
    }

    @Test
    void staleCompletionCannotCloseNewlyOpenedCircuit() {
        assertThat(circuit.execute(() -> {
            failProvider();
            failProvider();
            return "earlier call";
        })).isEqualTo("earlier call");
        assertOpen();
    }
}
