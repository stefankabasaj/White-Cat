package com.whitecat.os.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class CrmFlowIT extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void concurrentStageChangesRecordOnlyOneTransition() throws Exception {
        Account a = register();
        UUID won = stageId(a, "Won");
        String id = createDeal(a, "Close once", stageId(a, "Lead"), 1000).get("id").asText();
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.await();
                return read(call(a, patch("/api/crm/deals/" + id + "/stage"), Map.of("stageId", won.toString()))
                        .andExpect(status().isOk())).get("stageKind").asText();
            });
            var second = workers.submit(() -> {
                start.await();
                return read(call(a, patch("/api/crm/deals/" + id + "/stage"), Map.of("stageId", won.toString()))
                        .andExpect(status().isOk())).get("stageKind").asText();
            });
            start.countDown();
            assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo("WON");
            assertThat(second.get(20, TimeUnit.SECONDS)).isEqualTo("WON");
        }
        assertThat(jdbc.queryForObject(
                "select count(*) from audit_log where organization_id = ? and entity_id = cast(? as uuid) and action = 'deal.stage_changed'",
                Long.class, a.organizationId(), id)).isEqualTo(1L);
    }

    @Test
    void newOrganizationGetsTheDefaultPipeline() throws Exception {
        Account a = register();

        JsonNode stages = read(call(a, get("/api/crm/pipeline/stages"), null).andExpect(status().isOk()));

        assertThat(stages.size()).isEqualTo(6);
        assertThat(stages.get(0).get("name").asText()).isEqualTo("Lead");
        assertThat(stages.get(4).get("kind").asText()).isEqualTo("WON");
    }

    @Test
    void dealLifecycleDrivesTheDashboard() throws Exception {
        Account a = register();
        UUID lead = stageId(a, "Lead");
        UUID won = stageId(a, "Won");
        JsonNode company = createCompany(a, "Dashboard Co", "CLIENT");
        JsonNode contact = read(call(a, post("/api/crm/contacts"), Map.of("firstName", "Ada", "lastName", "Lovelace",
                "companyId", company.get("id").asText())).andExpect(status().isCreated()));
        assertThat(contact.get("companyName").asText()).isEqualTo("Dashboard Co");

        JsonNode deal = createDeal(a, "Big project", lead, 12000);
        String dealId = deal.get("id").asText();
        assertThat(deal.get("closedAt").isNull()).isTrue();

        JsonNode open = read(call(a, get("/api/dashboard/summary"), null));
        assertThat(open.at("/kpis/openPipelineValue").asDouble()).isEqualTo(12000.0);
        assertThat(open.at("/kpis/openDeals").asInt()).isEqualTo(1);
        assertThat(open.at("/kpis/wonThisMonth").asDouble()).isZero();

        // winning the deal stamps closedAt and moves the money from pipeline to revenue
        JsonNode moved = read(call(a, patch("/api/crm/deals/" + dealId + "/stage"),
                Map.of("stageId", won.toString())).andExpect(status().isOk()));
        assertThat(moved.get("stageKind").asText()).isEqualTo("WON");
        assertThat(moved.get("closedAt").isNull()).isFalse();

        JsonNode closed = read(call(a, get("/api/dashboard/summary"), null));
        assertThat(closed.at("/kpis/openPipelineValue").asDouble()).isZero();
        assertThat(closed.at("/kpis/wonThisMonth").asDouble()).isEqualTo(12000.0);
        assertThat(closed.at("/kpis/winRate90d").asDouble()).isEqualTo(1.0);

        // reopening clears closedAt
        JsonNode reopened = read(call(a, patch("/api/crm/deals/" + dealId + "/stage"),
                Map.of("stageId", lead.toString())).andExpect(status().isOk()));
        assertThat(reopened.get("closedAt").isNull()).isTrue();

        // the activity feed is fed by the audit log
        JsonNode activity = read(call(a, get("/api/dashboard/summary"), null)).get("recentActivity");
        assertThat(activity.toString()).contains("deal.stage_changed");
    }

    @Test
    void validationReportsFieldErrors() throws Exception {
        Account a = register();

        call(a, post("/api/crm/companies"), Map.of("name", "   ", "type", "CLIENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.name").exists());
        call(a, post("/api/crm/deals"), Map.of("title", "Negative", "stageId", stageId(a, "Lead").toString(),
                "amount", -5)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void searchPaginationAndSortingWork() throws Exception {
        Account a = register();
        createCompany(a, "Alpha Works", "CLIENT");
        createCompany(a, "Beta Labs", "PROSPECT");
        createCompany(a, "Gamma Alpine", "CLIENT");

        JsonNode search = read(call(a, get("/api/crm/companies").param("q", "alp"), null).andExpect(status().isOk()));
        assertThat(search.get("totalItems").asInt()).isEqualTo(2);

        JsonNode clients = read(call(a, get("/api/crm/companies").param("type", "CLIENT"), null));
        assertThat(clients.get("totalItems").asInt()).isEqualTo(2);

        JsonNode page = read(call(a, get("/api/crm/companies").param("size", "2").param("sort", "name")
                .param("dir", "desc"), null));
        assertThat(page.get("totalItems").asInt()).isEqualTo(3);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("items").size()).isEqualTo(2);
        assertThat(page.at("/items/0/name").asText()).isEqualTo("Gamma Alpine");
    }

    @Test
    void likeWildcardsInSearchAreTreatedLiterally() throws Exception {
        Account a = register();
        createCompany(a, "100% Organic", "CLIENT");
        createCompany(a, "Plain Co", "CLIENT");

        JsonNode result = read(call(a, get("/api/crm/companies").param("q", "%"), null).andExpect(status().isOk()));

        assertThat(result.get("totalItems").asInt()).isEqualTo(1);
        assertThat(result.at("/items/0/name").asText()).isEqualTo("100% Organic");
    }

    @Test
    void boardGroupsDealsByStageWithTotals() throws Exception {
        Account a = register();
        createDeal(a, "One", stageId(a, "Lead"), 1000);
        createDeal(a, "Two", stageId(a, "Lead"), 2500);
        createDeal(a, "Three", stageId(a, "Proposal"), 4000);

        JsonNode board = read(call(a, get("/api/crm/deals/board"), null).andExpect(status().isOk()));

        assertThat(board.size()).isEqualTo(6);
        assertThat(board.at("/0/dealCount").asInt()).isEqualTo(2);
        assertThat(board.at("/0/totalAmount").asDouble()).isEqualTo(3500.0);
        assertThat(board.at("/2/dealCount").asInt()).isEqualTo(1);
        assertThat(board.at("/0/deals").size()).isEqualTo(2);
    }

    @Test
    void deletingACompanyKeepsItsDealsAndContacts() throws Exception {
        Account a = register();
        String companyId = createCompany(a, "Doomed Co", "CLIENT").get("id").asText();
        JsonNode deal = read(call(a, post("/api/crm/deals"), Map.of("title", "Survivor",
                "stageId", stageId(a, "Lead").toString(), "amount", 10, "companyId", companyId))
                .andExpect(status().isCreated()));

        call(a, delete("/api/crm/companies/" + companyId), null).andExpect(status().isNoContent());

        JsonNode after = read(call(a, get("/api/crm/deals/" + deal.get("id").asText()), null)
                .andExpect(status().isOk()));
        assertThat(after.get("companyId").isNull()).isTrue();
    }

    @Test
    void exampleDataCanBeLoadedOnceAndRemovedCleanly() throws Exception {
        Account a = register();
        call(a, get("/api/dashboard/summary"), null).andExpect(jsonPath("$.empty").value(true));

        call(a, post("/api/demo-data"), null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.loaded").value(true));
        call(a, post("/api/demo-data"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEMO_ALREADY_LOADED"));

        JsonNode summary = read(call(a, get("/api/dashboard/summary"), null));
        assertThat(summary.get("empty").asBoolean()).isFalse();
        assertThat(summary.at("/counts/clients").asInt()).isEqualTo(4);
        assertThat(summary.at("/counts/activeProjects").asInt()).isPositive();
        assertThat(summary.at("/counts/openTasks").asInt()).isPositive();
        assertThat(summary.at("/kpis/openDeals").asInt()).isEqualTo(8);
        assertThat(summary.at("/kpis/openPipelineValue").asDouble()).isEqualTo(224500.0);
        assertThat(summary.get("signals").toString()).contains("overdue-deals", "overdue-tasks", "overdue-invoices");
        assertThat(summary.get("revenueByMonth").size()).isEqualTo(6);

        // everything loaded is flagged as an example
        JsonNode deals = read(call(a, get("/api/crm/deals").param("size", "100"), null));
        for (JsonNode d : deals.get("items")) {
            assertThat(d.get("demo").asBoolean()).isTrue();
        }

        // real data created by the user survives removal of the examples
        JsonNode real = createCompany(a, "My Real Client", "CLIENT");
        call(a, delete("/api/demo-data"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loaded").value(false));

        JsonNode companies = read(call(a, get("/api/crm/companies"), null));
        assertThat(companies.get("totalItems").asInt()).isEqualTo(1);
        assertThat(companies.at("/items/0/id").asText()).isEqualTo(real.get("id").asText());
        assertThat(read(call(a, get("/api/crm/deals"), null)).get("totalItems").asInt()).isZero();
    }
}
