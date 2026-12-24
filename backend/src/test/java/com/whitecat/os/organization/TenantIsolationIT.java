package com.whitecat.os.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Exercises tenant isolation at the API and relationship boundaries. */
class TenantIsolationIT extends AbstractIntegrationTest {

    @Test
    void organizationBCannotReadChangeOrDeleteOrganizationAData() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");
        String companyId = createCompany(a, "A's Secret Client", "CLIENT").get("id").asText();

        // B is a full OWNER of its own org, so the 404s below come from tenant scoping, not from roles
        call(b, get("/api/crm/companies/" + companyId), null).andExpect(status().isNotFound());
        call(b, put("/api/crm/companies/" + companyId), Map.of("name", "Hijacked", "type", "CLIENT"))
                .andExpect(status().isNotFound());
        call(b, delete("/api/crm/companies/" + companyId), null).andExpect(status().isNotFound());

        JsonNode bList = read(call(b, get("/api/crm/companies"), null).andExpect(status().isOk()));
        assertThat(bList.get("totalItems").asInt()).isZero();

        // untouched for A
        JsonNode aCompany = read(call(a, get("/api/crm/companies/" + companyId), null).andExpect(status().isOk()));
        assertThat(aCompany.get("name").asText()).isEqualTo("A's Secret Client");
    }

    @Test
    void referencesToAnotherTenantsRecordsAreRejected() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");
        String aCompany = createCompany(a, "A Co", "CLIENT").get("id").asText();
        UUID aLeadStage = stageId(a, "Lead");
        UUID bLeadStage = stageId(b, "Lead");

        // B tries to attach A's company / use A's stage when creating its own deal
        call(b, post("/api/crm/deals"), Map.of("title", "x", "stageId", bLeadStage.toString(),
                "amount", 10, "companyId", aCompany)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPANY"));
        call(b, post("/api/crm/deals"), Map.of("title", "x", "stageId", aLeadStage.toString(), "amount", 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STAGE"));
        call(b, post("/api/crm/contacts"), Map.of("firstName", "A", "lastName", "B", "companyId", aCompany))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dashboardNumbersNeverIncludeAnotherTenant() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");
        createCompany(a, "A Client", "CLIENT");
        createDeal(a, "A deal", stageId(a, "Lead"), 5000);

        JsonNode bSummary = read(call(b, get("/api/dashboard/summary"), null).andExpect(status().isOk()));
        assertThat(bSummary.get("empty").asBoolean()).isTrue();
        assertThat(bSummary.at("/counts/clients").asInt()).isZero();
        assertThat(bSummary.at("/kpis/openDeals").asInt()).isZero();
        assertThat(bSummary.at("/kpis/openPipelineValue").asDouble()).isZero();

        JsonNode aSummary = read(call(a, get("/api/dashboard/summary"), null).andExpect(status().isOk()));
        assertThat(aSummary.at("/counts/clients").asInt()).isEqualTo(1);
        assertThat(aSummary.at("/kpis/openPipelineValue").asDouble()).isEqualTo(5000.0);
    }

    @Test
    void aTokenForAnOrganizationTheUserDoesNotBelongToIsUseless() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");
        // Keep the genuine credential version so rejection exercises membership, not token revocation.
        UUID credentialVersion = jwtService.parse(a.accessToken()).orElseThrow().credentialVersion();
        String forged = jwtService.createAccessToken(a.userId(), b.organizationId(), credentialVersion);

        mvc.perform(get("/api/crm/companies").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void projectsAndTasksRemainIsolatedAcrossOrganizations() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");

        JsonNode project = read(call(a, post("/api/projects"),
                Map.of("name", "Private project", "status", "ACTIVE"))
                .andExpect(status().isCreated()));
        String projectId = project.get("id").asText();
        Map<String, String> taskRequest = Map.of(
                "projectId", projectId, "title", "Private task",
                "status", "TODO", "priority", "MEDIUM");
        JsonNode task = read(call(a, post("/api/tasks"), taskRequest)
                .andExpect(status().isCreated()));
        String taskId = task.get("id").asText();

        call(b, get("/api/projects/" + projectId), null).andExpect(status().isNotFound());
        call(b, put("/api/projects/" + projectId),
                Map.of("name", "Changed", "status", "ACTIVE")).andExpect(status().isNotFound());
        call(b, delete("/api/projects/" + projectId), null).andExpect(status().isNotFound());
        call(b, post("/api/tasks"), taskRequest).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROJECT"));
        call(b, put("/api/tasks/" + taskId), taskRequest).andExpect(status().isNotFound());
        call(b, delete("/api/tasks/" + taskId), null).andExpect(status().isNotFound());

        JsonNode projects = read(call(b, get("/api/projects"), null).andExpect(status().isOk()));
        JsonNode tasks = read(call(b, get("/api/tasks").param("projectId", projectId), null)
                .andExpect(status().isOk()));
        assertThat(projects.get("totalItems").asInt()).isZero();
        assertThat(tasks.get("totalItems").asInt()).isZero();

        JsonNode original = read(call(a, get("/api/projects/" + projectId), null)
                .andExpect(status().isOk()));
        assertThat(original.get("name").asText()).isEqualTo("Private project");
        assertThat(original.get("taskCount").asInt()).isEqualTo(1);
    }

    @Test
    void cannotSwitchIntoAnOrganizationWithoutMembership() throws Exception {
        Account a = register("Org A");
        Account b = register("Org B");

        call(a, post("/api/auth/switch-organization"), Map.of("organizationId", b.organizationId().toString()))
                .andExpect(status().isNotFound());
    }
}
