package com.whitecat.os.automation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class AutomationFlowIT extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AutomationEngine engine;

    private String project(Account who) throws Exception {
        return read(call(who, post("/api/projects"), Map.of("name", "Retainer " + System.nanoTime(), "status", "ACTIVE"))
                .andExpect(status().isCreated())).get("id").asText();
    }

    private Map<String, Object> rule(String projectId, int days, boolean enabled) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Chase overdue");
        body.put("enabled", enabled);
        body.put("minDaysOverdue", days);
        body.put("projectId", projectId);
        body.put("taskTitle", "Chase {number} for {client}");
        body.put("taskPriority", "HIGH");
        return body;
    }

    /** A SENT invoice whose due date is {@code daysAgo} days in the past. */
    private String sentInvoice(Account who, int daysAgo) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("issueDate", LocalDate.now().minusDays(daysAgo + 5L).toString());
        body.put("dueDate", LocalDate.now().minusDays(daysAgo).toString());
        body.put("items", List.of(Map.of("description", "Work", "quantity", 1, "unitPrice", 100)));
        String id = read(call(who, post("/api/invoices"), body).andExpect(status().isCreated())).get("id").asText();
        call(who, patch("/api/invoices/" + id + "/status"), Map.of("status", "SENT")).andExpect(status().isOk());
        return id;
    }

    private JsonNode runNow(Account who) throws Exception {
        return read(call(who, post("/api/automations/run"), null).andExpect(status().isOk()));
    }

    private int taskCount(Account who, String projectId) throws Exception {
        return read(call(who, get("/api/tasks?projectId=" + projectId), null).andExpect(status().isOk()))
                .get("items").size();
    }

    @Test
    void ruleCreatesOneTaskPerOverdueInvoiceAndNeverDuplicates() throws Exception {
        Account a = register();
        String projectId = project(a);
        call(a, post("/api/automations"), rule(projectId, 3, true)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.paused").value(false)).andExpect(jsonPath("$.runCount").value(0));
        sentInvoice(a, 10);   // qualifies
        sentInvoice(a, 1);    // overdue but under the 3-day threshold
        String draft = read(call(a, post("/api/invoices"), Map.of(
                "issueDate", LocalDate.now().minusDays(30).toString(), "dueDate", LocalDate.now().minusDays(20).toString(),
                "items", List.of(Map.of("description", "W", "quantity", 1, "unitPrice", 1))))
                .andExpect(status().isCreated())).get("id").asText();   // draft: must be ignored
        assertThat(draft).isNotBlank();

        JsonNode first = runNow(a);
        assertThat(first.get("tasksCreated").asInt()).isEqualTo(1);
        assertThat(taskCount(a, projectId)).isEqualTo(1);

        JsonNode second = runNow(a);
        assertThat(second.get("tasksCreated").asInt()).isZero();
        assertThat(taskCount(a, projectId)).isEqualTo(1);

        JsonNode runs = read(call(a, get("/api/automations/runs"), null).andExpect(status().isOk()));
        assertThat(runs.get("totalItems").asInt()).isEqualTo(1);
        assertThat(runs.at("/items/0/taskId").isNull()).isFalse();
        assertThat(runs.at("/items/0/taskTitle").asText()).startsWith("Chase INV-");
    }

    @Test
    void disabledRulesDoNothingAndPaidInvoicesAreIgnored() throws Exception {
        Account a = register();
        String projectId = project(a);
        String ruleId = read(call(a, post("/api/automations"), rule(projectId, 0, false))
                .andExpect(status().isCreated())).get("id").asText();
        String invoice = sentInvoice(a, 5);
        assertThat(runNow(a).get("tasksCreated").asInt()).isZero();

        call(a, put("/api/automations/" + ruleId), rule(projectId, 0, true)).andExpect(status().isOk());
        call(a, patch("/api/invoices/" + invoice + "/status"), Map.of("status", "PAID")).andExpect(status().isOk());
        assertThat(runNow(a).get("tasksCreated").asInt()).isZero();
        assertThat(taskCount(a, projectId)).isZero();
    }

    @Test
    void rechecksRulesAndInvoicesBeforeClaimingStaleCandidates() throws Exception {
        Account a = register();
        String projectId = project(a);
        UUID ruleId = UUID.fromString(read(call(a, post("/api/automations"), rule(projectId, 0, true))
                .andExpect(status().isCreated())).get("id").asText());
        UUID invoiceId = UUID.fromString(sentInvoice(a, 5));

        call(a, put("/api/automations/" + ruleId), rule(projectId, 0, false)).andExpect(status().isOk());
        assertThat(engine.processCandidate(a.organizationId(), ruleId, invoiceId)).isFalse();

        call(a, put("/api/automations/" + ruleId), rule(projectId, 10, true)).andExpect(status().isOk());
        assertThat(engine.processCandidate(a.organizationId(), ruleId, invoiceId)).isFalse();

        call(a, put("/api/automations/" + ruleId), rule(projectId, 0, true)).andExpect(status().isOk());
        call(a, patch("/api/invoices/" + invoiceId + "/status"), Map.of("status", "PAID")).andExpect(status().isOk());
        assertThat(engine.processCandidate(a.organizationId(), ruleId, invoiceId)).isFalse();
        assertThat(taskCount(a, projectId)).isZero();
    }

    @Test
    void concurrentWorkersCreateOnlyOneTask() throws Exception {
        Account a = register();
        String projectId = project(a);
        UUID ruleId = UUID.fromString(read(call(a, post("/api/automations"), rule(projectId, 0, true))
                .andExpect(status().isCreated())).get("id").asText());
        UUID invoiceId = UUID.fromString(sentInvoice(a, 5));
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.await();
                return engine.processCandidate(a.organizationId(), ruleId, invoiceId);
            });
            var second = workers.submit(() -> {
                start.await();
                return engine.processCandidate(a.organizationId(), ruleId, invoiceId);
            });
            start.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(taskCount(a, projectId)).isEqualTo(1);
    }

    @Test
    void deletingTheProjectPausesTheRuleInsteadOfDeletingIt() throws Exception {
        Account a = register();
        String projectId = project(a);
        String ruleId = read(call(a, post("/api/automations"), rule(projectId, 0, true))
                .andExpect(status().isCreated())).get("id").asText();
        sentInvoice(a, 5);
        call(a, delete("/api/projects/" + projectId), null).andExpect(status().isNoContent());

        JsonNode rules = read(call(a, get("/api/automations"), null).andExpect(status().isOk()));
        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).get("id").asText()).isEqualTo(ruleId);
        assertThat(rules.get(0).get("paused").asBoolean()).isTrue();
        assertThat(runNow(a).get("tasksCreated").asInt()).isZero();
    }

    @Test
    void organizationsAreIsolatedAndRunNowOnlyTouchesTheCallersOrganization() throws Exception {
        Account a = register();
        Account b = register();
        String projectA = project(a);
        String projectB = project(b);
        String ruleA = read(call(a, post("/api/automations"), rule(projectA, 0, true))
                .andExpect(status().isCreated())).get("id").asText();
        call(b, post("/api/automations"), rule(projectB, 0, true)).andExpect(status().isCreated());
        sentInvoice(a, 5);
        sentInvoice(b, 5);

        assertThat(runNow(a).get("tasksCreated").asInt()).isEqualTo(1);
        assertThat(taskCount(b, projectB)).isZero();

        // B cannot see, edit or delete A's rule, and cannot point a rule at A's project
        assertThat(read(call(b, get("/api/automations"), null).andExpect(status().isOk()))).hasSize(1);
        call(b, put("/api/automations/" + ruleA), rule(projectB, 0, true)).andExpect(status().isNotFound());
        call(b, delete("/api/automations/" + ruleA), null).andExpect(status().isNotFound());
        call(b, post("/api/automations"), rule(projectA, 0, true)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROJECT"));
    }

    @Test
    void validationAndRoles() throws Exception {
        Account owner = register();
        String projectId = project(owner);
        call(owner, post("/api/automations"), rule(projectId, -1, true)).andExpect(status().isBadRequest());
        call(owner, post("/api/automations"), rule(projectId, 366, true)).andExpect(status().isBadRequest());
        Map<String, Object> badPriority = rule(projectId, 0, true);
        badPriority.put("taskPriority", "URGENT");
        call(owner, post("/api/automations"), badPriority).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRIORITY"));
        call(null, get("/api/automations"), null).andExpect(status().isUnauthorized());

        String memberEmail = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, memberEmail, "MEMBER"), memberEmail);
        call(member, get("/api/automations"), null).andExpect(status().isOk());
        call(member, post("/api/automations"), rule(projectId, 0, true)).andExpect(status().isForbidden());
        call(member, post("/api/automations/run"), null).andExpect(status().isForbidden());
    }

    @Test
    void aFailedTaskRollsBackItsClaimSoTheInvoiceIsRetried() throws Exception {
        Account a = register();
        String projectId = project(a);
        call(a, post("/api/automations"), rule(projectId, 0, true)).andExpect(status().isCreated());
        sentInvoice(a, 5);
        // make task creation fail inside the transaction, after the claim insert
        jdbc.execute("create or replace function wc_test_block_tasks() returns trigger as $$ begin "
                + "raise exception 'blocked'; end $$ language plpgsql");
        jdbc.execute("create trigger wc_test_block before insert on tasks for each row "
                + "when (new.organization_id = '" + a.organizationId() + "') execute function wc_test_block_tasks()");
        try {
            assertThat(runNow(a).get("tasksCreated").asInt()).isZero();
            assertThat(read(call(a, get("/api/automations/runs"), null)).get("totalItems").asInt()).isZero();
        } finally {
            jdbc.execute("drop trigger wc_test_block on tasks");
        }
        assertThat(runNow(a).get("tasksCreated").asInt()).isEqualTo(1);
    }
}
