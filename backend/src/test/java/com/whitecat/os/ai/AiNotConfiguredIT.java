package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** No API key in the test profile: the real client must say so honestly instead of inventing an answer. */
class AiNotConfiguredIT extends AbstractIntegrationTest {

    @Test
    void reportsNotConfiguredAndRefusesToAnswer() throws Exception {
        Account a = register();

        JsonNode status = read(call(a, get("/api/ai/status"), null).andExpect(status().isOk()));
        assertThat(status.get("configured").asBoolean()).isFalse();
        assertThat(status.get("model").isNull()).isTrue();

        call(a, post("/api/ai/requests"), Map.of("prompt", "Hello"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"));
        assertThat(read(call(a, get("/api/ai/requests"), null)).get("totalItems").asInt()).isZero();
    }
}
