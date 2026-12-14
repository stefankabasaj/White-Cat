package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.whitecat.os.AbstractIntegrationTest;
import com.whitecat.os.ai.LlmClient.LlmResult;
import com.whitecat.os.support.FakeLlmConfig;
import com.whitecat.os.common.ApiException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@Import(FakeLlmConfig.class)
@TestPropertySource(properties = "app.ai.monthly-request-limit=2")
class AiLimitIT extends AbstractIntegrationTest {

    @Autowired
    AiRequestQuota quota;

    @Autowired
    NamedParameterJdbcTemplate jdbc;

    @Test
    void separateQuotaInstancesShareTheSameAtomicAllowance() throws Exception {
        Account account = register();
        AiRequestQuota secondInstance = new AiRequestQuota(jdbc, 12);
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(6)) {
            var attempts = IntStream.range(0, 6).mapToObj(i -> workers.submit(() -> {
                start.await();
                try {
                    (i % 2 == 0 ? quota : secondInstance).reserve(account.organizationId(), 2);
                    return true;
                } catch (ApiException e) {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    return false;
                }
            })).toList();
            start.countDown();
            int accepted = 0;
            for (var attempt : attempts) {
                if (attempt.get(15, TimeUnit.SECONDS)) accepted++;
            }
            assertThat(accepted).isEqualTo(2);
        }
        assertThat(secondInstance.usedThisMonth(account.organizationId())).isEqualTo(2);
        Account other = register();
        assertThat(quota.usedThisMonth(other.organizationId())).isZero();
    }

    @Test
    void sharedShortWindowRejectionRollsBackMonthlyUsageAndRecovers() throws Exception {
        Account account = register();
        jdbc.update("""
                insert into ai_admission_rate (organization_id, window_start, requests)
                values (:org, statement_timestamp(), 12)
                """, Map.of("org", account.organizationId()));
        int calls = FakeLlmConfig.CALLS.get();
        call(account, post("/api/ai/requests"), Map.of("prompt", "Rate limited"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AI_RATE_LIMIT"));
        assertThat(quota.usedThisMonth(account.organizationId())).isZero();
        assertThat(FakeLlmConfig.CALLS.get()).isEqualTo(calls);

        jdbc.update("""
                update ai_admission_rate set window_start = statement_timestamp() - interval '61 seconds'
                where organization_id = :org
                """, Map.of("org", account.organizationId()));
        FakeLlmConfig.NEXT.set(() -> new LlmResult("Recovered", List.of(), 1, 1));
        call(account, post("/api/ai/requests"), Map.of("prompt", "Retry"))
                .andExpect(status().isCreated());
        assertThat(quota.usedThisMonth(account.organizationId())).isEqualTo(1);
    }

    @Test
    void failedProviderCallsConsumeTheAllowance() throws Exception {
        Account account = register();
        FakeLlmConfig.NEXT.set(() -> {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_UPSTREAM_ERROR", "Provider unavailable");
        });
        call(account, post("/api/ai/requests"), Map.of("prompt", "One")).andExpect(status().isBadGateway());
        call(account, post("/api/ai/requests"), Map.of("prompt", "Two")).andExpect(status().isBadGateway());
        int calls = FakeLlmConfig.CALLS.get();
        call(account, post("/api/ai/requests"), Map.of("prompt", "Three")).andExpect(status().isTooManyRequests());
        assertThat(FakeLlmConfig.CALLS.get()).isEqualTo(calls);
        call(account, get("/api/ai/status"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.usedThisMonth").value(2));
    }

    @Test
    void previousMonthUsageDoesNotReduceTheCurrentAllowance() throws Exception {
        Account account = register();
        jdbc.update("""
                insert into ai_monthly_usage (organization_id, month_start, requests)
                values (:org, (date_trunc('month', current_timestamp at time zone 'UTC') - interval '1 month')::date, 200)
                """, Map.of("org", account.organizationId()));
        assertThat(quota.usedThisMonth(account.organizationId())).isZero();
        quota.reserve(account.organizationId(), 2);
        assertThat(quota.usedThisMonth(account.organizationId())).isEqualTo(1);
    }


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
