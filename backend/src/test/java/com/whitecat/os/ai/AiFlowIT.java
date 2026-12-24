package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import com.whitecat.os.ai.LlmClient.LlmResult;
import com.whitecat.os.ai.LlmClient.RawAction;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.support.FakeLlmConfig;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

@Import(FakeLlmConfig.class)
class AiFlowIT extends AbstractIntegrationTest {

    @Autowired AiConcurrencyLimiter limiter;

    private String createProject(Account who, String name) throws Exception {
        return read(call(who, post("/api/projects"), Map.of("name", name, "status", "ACTIVE"))
                .andExpect(status().isCreated())).get("id").asText();
    }

    private void answer(String reply, RawAction... actions) {
        FakeLlmConfig.NEXT.set(() -> new LlmResult(reply, List.of(actions), 100, 40));
    }

    private RawAction task(String projectId, String title) {
        return new RawAction("CREATE_TASK", projectId, title, "Details", "HIGH", null, "Because it is overdue");
    }

    private JsonNode ask(Account who, String prompt) throws Exception {
        return read(call(who, post("/api/ai/requests"), Map.of("prompt", prompt)).andExpect(status().isCreated()));
    }

    @Test
    void proposalsAreStoredAsPendingAndDoNothingUntilApproved() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Alpha");
        answer("Here is a plan.", task(projectId, "Follow up with client"));

        JsonNode request = ask(a, "What should we do this week?");

        assertThat(request.get("reply").asText()).isEqualTo("Here is a plan.");
        assertThat(request.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(request.get("inputTokens").asInt()).isEqualTo(100);
        assertThat(request.get("actions")).hasSize(1);
        JsonNode action = request.at("/actions/0");
        assertThat(action.get("status").asText()).isEqualTo("PENDING");
        assertThat(action.get("projectName").asText()).isEqualTo("Alpha");
        // nothing exists yet
        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isZero();
    }

    @Test
    void approvingCreatesTheTaskOnceAsTheApprover() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Alpha");
        answer("Plan.", task(projectId, "Follow up with client"));
        String actionId = ask(a, "Plan the week").at("/actions/0/id").asText();

        JsonNode approved = read(call(a, post("/api/ai/actions/" + actionId + "/approve"), null)
                .andExpect(status().isOk()));

        assertThat(approved.get("status").asText()).isEqualTo("EXECUTED");
        assertThat(approved.get("resultTaskId").isNull()).isFalse();
        assertThat(approved.get("decidedByName").isNull()).isFalse();
        JsonNode tasks = read(call(a, get("/api/tasks"), null));
        assertThat(tasks.get("totalItems").asInt()).isEqualTo(1);
        assertThat(tasks.at("/items/0/title").asText()).isEqualTo("Follow up with client");
        assertThat(tasks.at("/items/0/status").asText()).isEqualTo("TODO");

        // a second approval (or a rejection) of the same proposal is refused, and no second task appears
        call(a, post("/api/ai/actions/" + actionId + "/approve"), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACTION_ALREADY_DECIDED"));
        call(a, post("/api/ai/actions/" + actionId + "/reject"), null).andExpect(status().isConflict());
        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void rejectingCreatesNothing() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Alpha");
        answer("Plan.", task(projectId, "Not wanted"));
        String actionId = ask(a, "Plan").at("/actions/0/id").asText();

        JsonNode rejected = read(call(a, post("/api/ai/actions/" + actionId + "/reject"), null).andExpect(status().isOk()));

        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isZero();
        call(a, post("/api/ai/actions/" + actionId + "/approve"), null).andExpect(status().isConflict());
    }

    @Test
    void suggestionsForOtherOrganizationsProjectsAreDropped() throws Exception {
        Account a = register();
        Account b = register();
        String mine = createProject(a, "Mine");
        String foreign = createProject(b, "Theirs");
        answer("Plan.", task(mine, "Legit"), task(foreign, "Cross-tenant"), task(UUID.randomUUID().toString(), "Made up"));

        JsonNode request = ask(a, "Plan");

        assertThat(request.get("actions")).hasSize(1);
        assertThat(request.at("/actions/0/title").asText()).isEqualTo("Legit");
    }

    @Test
    void thePromptContainsOnlyThisOrganizationsData() throws Exception {
        Account a = register();
        Account b = register();
        String mine = createProject(a, "Visible-Alpha-Project");
        createProject(b, "Secret-Beta-Project");
        answer("Nothing to add.");

        ask(a, "Summarise my projects");

        String prompt = FakeLlmConfig.LAST_USER.get();
        assertThat(prompt).contains("Visible-Alpha-Project").contains(mine).contains("Summarise my projects");
        assertThat(prompt).doesNotContain("Secret-Beta-Project");
        assertThat(FakeLlmConfig.LAST_SYSTEM.get()).contains("untrusted");
    }

    @Test
    void anotherOrganizationCannotDecideOrSeeProposals() throws Exception {
        Account a = register();
        Account b = register();
        String projectId = createProject(a, "Alpha");
        answer("Plan.", task(projectId, "Secret"));
        String actionId = ask(a, "Plan").at("/actions/0/id").asText();

        call(b, post("/api/ai/actions/" + actionId + "/approve"), null).andExpect(status().isNotFound());
        call(b, post("/api/ai/actions/" + actionId + "/reject"), null).andExpect(status().isNotFound());
        assertThat(read(call(b, get("/api/ai/requests"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(a, get("/api/ai/requests"), null)).get("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void roleRevokedDuringProviderCallPreventsSavingAndReturningAnswer() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, email, "MEMBER"), email);

        FakeLlmConfig.NEXT.set(() -> {
            try {
                call(owner, patch("/api/organization/members/" + member.userId()), Map.of("role", "VIEWER"))
                        .andExpect(status().isOk());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            return new LlmResult("Privileged response", List.of(), 100, 40);
        });

        call(member, post("/api/ai/requests"), Map.of("prompt", "Plan my work"))
                .andExpect(status().isForbidden());
        assertThat(read(call(owner, get("/api/ai/requests"), null)).get("totalItems").asInt()).isZero();
    }

    @Test
    void viewersCanReadHistoryButNotAskOrDecide() throws Exception {
        Account owner = register();
        String projectId = createProject(owner, "Alpha");
        answer("Plan.", task(projectId, "Task"));
        String actionId = ask(owner, "Plan").at("/actions/0/id").asText();
        String email = uniqueEmail();
        Account viewer = acceptAsNewUser(invite(owner, email, "VIEWER"), email);

        call(viewer, get("/api/ai/requests"), null).andExpect(status().isOk());
        call(viewer, get("/api/ai/status"), null).andExpect(status().isOk());
        call(viewer, post("/api/ai/requests"), Map.of("prompt", "Hello")).andExpect(status().isForbidden());
        call(viewer, post("/api/ai/actions/" + actionId + "/approve"), null).andExpect(status().isForbidden());
        call(viewer, post("/api/ai/actions/" + actionId + "/reject"), null).andExpect(status().isForbidden());
    }

    @Test
    void aFailingModelIsRecordedAndReportedWithoutLeakingDetails() throws Exception {
        Account a = register();
        FakeLlmConfig.NEXT.set(() -> {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_UPSTREAM_ERROR", "The AI service did not respond in time");
        });

        call(a, post("/api/ai/requests"), Map.of("prompt", "Hello"))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("AI_UPSTREAM_ERROR"));

        JsonNode history = read(call(a, get("/api/ai/requests"), null));
        assertThat(history.get("totalItems").asInt()).isEqualTo(1);
        assertThat(history.at("/items/0/status").asText()).isEqualTo("FAILED");
        assertThat(history.at("/items/0/actions")).isEmpty();
    }

    @Test
    void approvalFailsCleanlyWhenTheProjectWasDeletedMeanwhile() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Short-lived");
        answer("Plan.", task(projectId, "Orphan"));
        String actionId = ask(a, "Plan").at("/actions/0/id").asText();
        call(a, delete("/api/projects/" + projectId), null).andExpect(status().isNoContent());

        call(a, post("/api/ai/actions/" + actionId + "/approve"), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PROJECT"));

        JsonNode history = read(call(a, get("/api/ai/requests"), null));
        assertThat(history.at("/items/0/actions/0/status").asText()).isEqualTo("FAILED");
        assertThat(history.at("/items/0/actions/0/error").isNull()).isFalse();
        call(a, post("/api/ai/actions/" + actionId + "/approve"), null).andExpect(status().isConflict());
    }

    @Test
    void blankAndOversizedPromptsAreRejected() throws Exception {
        Account a = register();
        answer("Never used.");
        int before = FakeLlmConfig.CALLS.get();

        call(a, post("/api/ai/requests"), Map.of("prompt", "   ")).andExpect(status().isBadRequest());
        call(a, post("/api/ai/requests"), Map.of("prompt", "x".repeat(4001))).andExpect(status().isBadRequest());

        assertThat(FakeLlmConfig.CALLS.get()).isEqualTo(before);
    }

    @Test
    void saturatedAiDoesNotConsumeQuotaOrCallProvider() throws Exception {
        Account account = register();
        int calls = FakeLlmConfig.CALLS.get();
        limiter.execute(() -> limiter.execute(() -> limiter.execute(() -> limiter.execute(() -> {
            try {
                call(account, post("/api/ai/requests"), Map.of("prompt", "Plan"))
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("AI_BUSY"));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            return null;
        }))));
        assertThat(FakeLlmConfig.CALLS.get()).isEqualTo(calls);
        assertThat(read(call(account, get("/api/ai/status"), null)).get("usedThisMonth").asLong()).isZero();
        answer("Recovered");
        assertThat(ask(account, "Plan").get("reply").asText()).isEqualTo("Recovered");
    }

    @Test
    void statusReportsUsage() throws Exception {
        Account a = register();
        answer("Hi.");
        ask(a, "One");
        ask(a, "Two");

        JsonNode status = read(call(a, get("/api/ai/status"), null));

        assertThat(status.get("configured").asBoolean()).isTrue();
        assertThat(status.get("usedThisMonth").asInt()).isEqualTo(2);
        assertThat(status.get("model").asText()).isEqualTo("fake-model");
    }
}
