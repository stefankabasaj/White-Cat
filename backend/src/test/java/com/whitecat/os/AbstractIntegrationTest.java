package com.whitecat.os;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whitecat.os.security.JwtService;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Boots the full application against a REAL PostgreSQL 16 (Testcontainers, requires Docker) with the
 * real Flyway migrations and Hibernate schema validation. One container is shared by all test classes;
 * tests stay independent because every test registers its own organization with unique emails.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "correct-horse-battery";

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected JwtService jwtService;

    public record Account(String email, String password, String accessToken, String refreshToken,
                          UUID userId, UUID organizationId) {
    }

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.test";
    }

    protected Account register() throws Exception {
        return register("Acme " + UUID.randomUUID().toString().substring(0, 6));
    }

    protected Account register(String organizationName) throws Exception {
        String email = uniqueEmail();
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "fullName", "Test User", "email", email, "password", PASSWORD,
                                "organizationName", organizationName))))
                .andExpect(status().isCreated())
                .andReturn();
        return toAccount(result, email, PASSWORD);
    }

    protected Account toAccount(MvcResult result, String email, String password) throws Exception {
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        Cookie refresh = result.getResponse().getCookie("wc_refresh");
        return new Account(email, password, body.get("accessToken").asText(),
                refresh == null ? null : refresh.getValue(),
                UUID.fromString(body.at("/me/user/id").asText()),
                UUID.fromString(body.at("/me/organization/id").asText()));
    }

    /** Performs a request as the given account (null = anonymous), optionally with a JSON body. */
    protected ResultActions call(Account who, MockHttpServletRequestBuilder request, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request;
        if (who != null) {
            builder = builder.header("Authorization", "Bearer " + who.accessToken());
        }
        if (body != null) {
            builder = builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(builder);
    }

    protected JsonNode read(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    protected JsonNode createCompany(Account who, String name, String type) throws Exception {
        return read(call(who, post("/api/crm/companies"), Map.of("name", name, "type", type))
                .andExpect(status().isCreated()));
    }

    protected UUID stageId(Account who, String stageName) throws Exception {
        JsonNode stages = read(call(who, get("/api/crm/pipeline/stages"), null).andExpect(status().isOk()));
        for (JsonNode stage : stages) {
            if (stage.get("name").asText().equals(stageName)) {
                return UUID.fromString(stage.get("id").asText());
            }
        }
        throw new AssertionError("No stage named " + stageName);
    }

    protected JsonNode createDeal(Account who, String title, UUID stageId, int amount) throws Exception {
        return read(call(who, post("/api/crm/deals"),
                Map.of("title", title, "stageId", stageId.toString(), "amount", amount))
                .andExpect(status().isCreated()));
    }

    /** Invites an email and returns the one-time token from the accept link. */
    protected String invite(Account owner, String email, String role) throws Exception {
        JsonNode created = read(call(owner, post("/api/organization/invitations"),
                Map.of("email", email, "role", role)).andExpect(status().isCreated()));
        String url = created.get("acceptUrl").asText();
        return url.substring(url.indexOf("token=") + "token=".length());
    }

    /** Accepts an invitation as a brand-new user and returns the resulting session. */
    protected Account acceptAsNewUser(String token, String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/accept-invitation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "token", token, "fullName", "Invited Person", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return toAccount(result, email, PASSWORD);
    }
}
