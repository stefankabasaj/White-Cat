package com.whitecat.os.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditPaginationIT extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void equalTimestampsHaveStableTenantScopedPageOrder() throws Exception {
        Account owner = register();
        Account other = register();
        createCompany(owner, "First", "CLIENT");
        createCompany(owner, "Second", "CLIENT");
        createCompany(other, "Other organization", "CLIENT");

        jdbc.update("update audit_log set created_at = current_timestamp where organization_id = ?",
                owner.organizationId());

        List<String> expected = jdbc.queryForList(
                "select cast(id as text) from audit_log where organization_id = ? order by created_at desc, id",
                String.class, owner.organizationId());
        assertThat(expected.size()).isGreaterThanOrEqualTo(2);

        List<String> actual = new ArrayList<>();
        for (int page = 0; page < expected.size(); page++) {
            JsonNode result = read(call(owner, get("/api/audit-log")
                    .param("page", Integer.toString(page)).param("size", "1"), null)
                    .andExpect(status().isOk()));
            assertThat(result.get("totalItems").asInt()).isEqualTo(expected.size());
            assertThat(result.get("items")).hasSize(1);
            actual.add(result.get("items").get(0).get("id").asText());
        }

        assertThat(actual).containsExactlyElementsOf(expected);
    }
}
