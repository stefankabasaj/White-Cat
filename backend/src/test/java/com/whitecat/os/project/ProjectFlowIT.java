package com.whitecat.os.project;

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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ProjectFlowIT extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private JsonNode createProject(Account who, String name, String status) throws Exception {
        return read(call(who, post("/api/projects"), Map.of("name", name, "status", status))
                .andExpect(status().isCreated()));
    }

    private JsonNode createTask(Account who, String projectId, String title, String status, String priority,
                                String dueDate) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectId", projectId);
        body.put("title", title);
        body.put("status", status);
        body.put("priority", priority);
        if (dueDate != null) {
            body.put("dueDate", dueDate);
        }
        return read(call(who, post("/api/tasks"), body).andExpect(status().isCreated()));
    }

    @Test
    void concurrentCompletionRecordsOnlyOneStatusChange() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Concurrent", "ACTIVE").get("id").asText();
        String id = createTask(a, projectId, "Finish once", "TODO", "HIGH", null).get("id").asText();
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.await();
                return read(call(a, patch("/api/tasks/" + id + "/status"), Map.of("status", "DONE"))
                        .andExpect(status().isOk())).get("completedAt").asText();
            });
            var second = workers.submit(() -> {
                start.await();
                return read(call(a, patch("/api/tasks/" + id + "/status"), Map.of("status", "DONE"))
                        .andExpect(status().isOk())).get("completedAt").asText();
            });
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject(
                "select count(*) from audit_log where organization_id = ? and entity_id = cast(? as uuid) and action = 'task.status_changed'",
                Long.class, a.organizationId(), id)).isEqualTo(1L);
    }

    @Test
    void progressIsDerivedFromTasksAndCompletionIsStamped() throws Exception {
        Account a = register();
        JsonNode company = createCompany(a, "Client Co", "CLIENT");
        JsonNode project = read(call(a, post("/api/projects"), Map.of("name", "Website", "status", "ACTIVE",
                "companyId", company.get("id").asText(), "budget", 5000)).andExpect(status().isCreated()));
        String projectId = project.get("id").asText();
        assertThat(project.get("companyName").asText()).isEqualTo("Client Co");
        assertThat(project.get("taskCount").asInt()).isZero();

        JsonNode t1 = createTask(a, projectId, "Design", "TODO", "HIGH", null);
        createTask(a, projectId, "Build", "IN_PROGRESS", "MEDIUM", null);
        assertThat(t1.get("completedAt").isNull()).isTrue();

        JsonNode done = read(call(a, patch("/api/tasks/" + t1.get("id").asText() + "/status"),
                Map.of("status", "DONE")).andExpect(status().isOk()));
        assertThat(done.get("completedAt").isNull()).isFalse();

        JsonNode loaded = read(call(a, get("/api/projects/" + projectId), null).andExpect(status().isOk()));
        assertThat(loaded.get("taskCount").asInt()).isEqualTo(2);
        assertThat(loaded.get("doneCount").asInt()).isEqualTo(1);

        // reopening clears completedAt
        JsonNode reopened = read(call(a, patch("/api/tasks/" + t1.get("id").asText() + "/status"),
                Map.of("status", "TODO")).andExpect(status().isOk()));
        assertThat(reopened.get("completedAt").isNull()).isTrue();
    }

    @Test
    void tasksAreFilteredAndSearchedWithinTheirProject() throws Exception {
        Account a = register();
        String p1 = createProject(a, "One", "ACTIVE").get("id").asText();
        String p2 = createProject(a, "Two", "ACTIVE").get("id").asText();
        createTask(a, p1, "Write spec", "TODO", "HIGH", null);
        createTask(a, p1, "Review spec", "DONE", "LOW", null);
        createTask(a, p2, "Unrelated", "TODO", "HIGH", null);

        JsonNode inP1 = read(call(a, get("/api/tasks").param("projectId", p1), null));
        assertThat(inP1.get("totalItems").asInt()).isEqualTo(2);

        JsonNode openHigh = read(call(a, get("/api/tasks").param("status", "TODO").param("priority", "HIGH"), null));
        assertThat(openHigh.get("totalItems").asInt()).isEqualTo(2);

        JsonNode search = read(call(a, get("/api/tasks").param("q", "SPEC"), null));
        assertThat(search.get("totalItems").asInt()).isEqualTo(2);
    }

    @Test
    void concurrentProjectDeletionRecordsOneAuditEvent() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Delete once", "ACTIVE").get("id").asText();
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> {
                start.await();
                return call(a, delete("/api/projects/" + projectId), null)
                        .andReturn().getResponse().getStatus();
            });
            var second = workers.submit(() -> {
                start.await();
                return call(a, delete("/api/projects/" + projectId), null)
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();
            assertThat(java.util.List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 404);
        }

        assertThat(jdbc.queryForObject(
                "select count(*) from audit_log where organization_id = ? and entity_id = cast(? as uuid) and action = 'project.deleted'",
                Long.class, a.organizationId(), projectId)).isEqualTo(1L);
    }

    @Test
    void deletingAProjectDeletesItsTasks() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Doomed", "ACTIVE").get("id").asText();
        createTask(a, projectId, "Goes too", "TODO", "LOW", null);

        call(a, delete("/api/projects/" + projectId), null).andExpect(status().isNoContent());

        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isZero();
        call(a, get("/api/projects/" + projectId), null).andExpect(status().isNotFound());
    }

    @Test
    void validationAndReferenceChecks() throws Exception {
        Account a = register();
        Account other = register();
        String otherCompany = createCompany(other, "Foreign Co", "CLIENT").get("id").asText();
        String projectId = createProject(a, "Mine", "ACTIVE").get("id").asText();

        call(a, post("/api/projects"), Map.of("name", " ", "status", "ACTIVE"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
        call(a, post("/api/projects"), Map.of("name", "Bad dates", "status", "ACTIVE",
                "startDate", "2026-05-01", "dueDate", "2026-04-01"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_DATES"));
        call(a, post("/api/projects"), Map.of("name", "Negative", "status", "ACTIVE", "budget", -1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.budget").exists());
        // another organization's company cannot be attached
        call(a, post("/api/projects"), Map.of("name", "Sneaky", "status", "ACTIVE", "companyId", otherCompany))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COMPANY"));
        // nor can a non-member be assigned a task
        call(a, post("/api/tasks"), Map.of("projectId", projectId, "title", "T", "status", "TODO",
                "priority", "LOW", "assigneeId", other.userId().toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
    }

    @Test
    void anotherOrganizationCannotSeeOrTouchProjectsOrTasks() throws Exception {
        Account a = register();
        Account b = register();
        String projectId = createProject(a, "Secret", "ACTIVE").get("id").asText();
        String taskId = createTask(a, projectId, "Secret task", "TODO", "HIGH", null).get("id").asText();

        call(b, get("/api/projects/" + projectId), null).andExpect(status().isNotFound());
        call(b, put("/api/projects/" + projectId), Map.of("name", "Hijacked", "status", "ACTIVE"))
                .andExpect(status().isNotFound());
        call(b, delete("/api/projects/" + projectId), null).andExpect(status().isNotFound());
        call(b, patch("/api/tasks/" + taskId + "/status"), Map.of("status", "DONE")).andExpect(status().isNotFound());
        // b cannot create a task inside a's project either
        call(b, post("/api/tasks"), Map.of("projectId", projectId, "title", "Injected", "status", "TODO",
                "priority", "LOW")).andExpect(status().isBadRequest());
        assertThat(read(call(b, get("/api/projects"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(b, get("/api/tasks"), null)).get("totalItems").asInt()).isZero();
    }

    @Test
    void taskCannotMoveToAnotherProject() throws Exception {
        Account a = register();
        String p1 = createProject(a, "One", "ACTIVE").get("id").asText();
        String p2 = createProject(a, "Two", "ACTIVE").get("id").asText();
        String taskId = createTask(a, p1, "Stays", "TODO", "LOW", null).get("id").asText();

        call(a, put("/api/tasks/" + taskId), Map.of("projectId", p2, "title", "Stays", "status", "TODO",
                "priority", "LOW")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROJECT_IMMUTABLE"));
    }

    @Test
    void viewerReadsButCannotWriteAndOnlyAdminsDelete() throws Exception {
        Account owner = register();
        String projectId = createProject(owner, "Shared", "ACTIVE").get("id").asText();
        String viewerEmail = uniqueEmail();
        Account viewer = acceptAsNewUser(invite(owner, viewerEmail, "VIEWER"), viewerEmail);
        String memberEmail = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, memberEmail, "MEMBER"), memberEmail);

        call(viewer, get("/api/projects/" + projectId), null).andExpect(status().isOk());
        call(viewer, post("/api/projects"), Map.of("name", "Nope", "status", "ACTIVE")).andExpect(status().isForbidden());
        call(viewer, post("/api/tasks"), Map.of("projectId", projectId, "title", "Nope", "status", "TODO",
                "priority", "LOW")).andExpect(status().isForbidden());

        call(member, post("/api/projects"), Map.of("name", "Member made", "status", "PLANNED"))
                .andExpect(status().isCreated());
        call(member, delete("/api/projects/" + projectId), null).andExpect(status().isForbidden());
    }

    @Test
    void dashboardShowsProjectCountsAndOverdueTaskSignal() throws Exception {
        Account a = register();
        String projectId = createProject(a, "Live", "ACTIVE").get("id").asText();
        createTask(a, projectId, "Late", "TODO", "HIGH", "2020-01-01");
        createTask(a, projectId, "Done long ago", "DONE", "LOW", "2020-01-01");

        JsonNode summary = read(call(a, get("/api/dashboard/summary"), null).andExpect(status().isOk()));

        assertThat(summary.get("empty").asBoolean()).isFalse();
        assertThat(summary.at("/counts/activeProjects").asInt()).isEqualTo(1);
        assertThat(summary.at("/counts/openTasks").asInt()).isEqualTo(1);
        assertThat(summary.get("signals").toString()).contains("overdue-tasks");
    }

    @Test
    void exampleDataIncludesProjectsAndRemovalClearsThem() throws Exception {
        Account a = register();

        call(a, post("/api/demo-data"), null).andExpect(status().isCreated());
        JsonNode projects = read(call(a, get("/api/projects"), null));
        assertThat(projects.get("totalItems").asInt()).isEqualTo(3);
        assertThat(projects.at("/items/0/demo").asBoolean()).isTrue();
        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isEqualTo(11);

        call(a, delete("/api/demo-data"), null)
                .andExpect(status().isOk());
        assertThat(read(call(a, get("/api/projects"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(a, get("/api/tasks"), null)).get("totalItems").asInt()).isZero();
    }
}
