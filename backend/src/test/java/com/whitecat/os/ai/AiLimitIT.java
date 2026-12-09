package com.whitecat.os.ai;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.whitecat.os.AbstractIntegrationTest;
import com.whitecat.os.ai.LlmClient.LlmResult;
import com.whitecat.os.support.FakeLlmConfig;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@Import(FakeLlmConfig.class)
@TestPropertySource(properties = "app.ai.monthly-request-limit=2")
class AiLimitIT extends AbstractIntegrationTest {

    @Test
    void theMonthlyRequestLimitIsEnforcedPerOrganization() throws Exception {
        Account a = register();
        Account b = register();
        FakeLlmConfig.NEXT.set(() -> new LlmResult("Hi.", List.of(), 1, 1));

        call(a, post("/api/ai/requests"), Map.of("prompt", "One")).andExpect(status().isCreated());
        call(a, post("/api/ai/requests"), Map.of("prompt", "Two")).andExpect(status().isCreated());
        call(a, post("/api/ai/requests"), Map.of("prompt", "Three")).andExpect(status().isTooManyRequests());

        // another organization has its own allowance
        call(b, post("/api/ai/requests"), Map.of("prompt", "One")).andExpect(status().isCreated());
    }
}
