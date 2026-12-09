package com.whitecat.os.support;

import com.whitecat.os.ai.LlmClient;
import com.whitecat.os.ai.LlmClient.LlmResult;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Replaces the real Anthropic client in integration tests (no network, no key). Tests set what the "model"
 * answers and can inspect the exact prompt that would have been sent.
 */
@TestConfiguration
public class FakeLlmConfig {

    public static final AtomicReference<Supplier<LlmResult>> NEXT = new AtomicReference<>();
    public static final AtomicReference<String> LAST_SYSTEM = new AtomicReference<>();
    public static final AtomicReference<String> LAST_USER = new AtomicReference<>();
    public static final AtomicInteger CALLS = new AtomicInteger();

    @Bean
    @Primary
    public LlmClient fakeLlmClient() {
        return new LlmClient() {
            @Override
            public boolean configured() {
                return true;
            }

            @Override
            public String model() {
                return "fake-model";
            }

            @Override
            public LlmResult complete(String system, String user) {
                CALLS.incrementAndGet();
                LAST_SYSTEM.set(system);
                LAST_USER.set(user);
                return NEXT.get().get();
            }
        };
    }
}
