package com.whitecat.os.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import com.whitecat.os.security.Tokens;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class AuthFlowIT extends AbstractIntegrationTest {

    @Autowired
    RefreshTokenRepository refreshTokens;

    @Autowired
    JdbcTemplate jdbc;

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/auth/refresh")
                .cookie(new Cookie("wc_refresh", token))
                .header("X-Requested-With", "test"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    @Test
    void registerCreatesOwnerSessionAndMeWorks() throws Exception {
        Account account = register("Zażółć Studio");

        JsonNode me = read(call(account, get("/api/me"), null).andExpect(status().isOk()));

        assertThat(me.at("/user/email").asText()).isEqualTo(account.email());
        assertThat(me.get("role").asText()).isEqualTo("OWNER");
        assertThat(me.at("/organization/slug").asText()).startsWith("zazolc-studio-");
        assertThat(account.refreshToken()).isNotBlank();
    }

    @Test
    void anonymousRequestsGetJsonProblemWith401() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void securityAndValidationErrorsReturnMatchingServerRequestIds() throws Exception {
        MvcResult unauthorized = mvc.perform(get("/api/me").header("X-Request-Id", "client-spoof"))
                .andExpect(status().isUnauthorized()).andReturn();
        String first = unauthorized.getResponse().getHeader("X-Request-Id");
        assertThat(first).isNotBlank().isNotEqualTo("client-spoof");
        assertThat(json.readTree(unauthorized.getResponse().getContentAsString()).get("requestId").asText())
                .isEqualTo(first);
        MvcResult invalid = mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andReturn();
        String second = invalid.getResponse().getHeader("X-Request-Id");
        assertThat(second).isNotBlank().isNotEqualTo(first);
        assertThat(json.readTree(invalid.getResponse().getContentAsString()).get("requestId").asText())
                .isEqualTo(second);
    }

    @Test
    void disablingAnAccountInvalidatesItsExistingAccessToken() throws Exception {
        Account account = register();
        call(account, get("/api/me"), null).andExpect(status().isOk());
        jdbc.update("update users set enabled = false where id = ?", account.userId());
        call(account, get("/api/me"), null).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        Account first = register();

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("fullName", "Dup", "email",
                                first.email().toUpperCase(), "password", PASSWORD, "organizationName", "Other"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void validationErrorsAreReportedPerField() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("fullName", "A", "email", "not-an-email",
                                "password", "short", "organizationName", "Org"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void refreshTokensRotateAndReuseKillsTheWholeFamily() throws Exception {
        Account account = register();

        MvcResult rotated = refresh(account.refreshToken()).andExpect(status().isOk()).andReturn();
        String newToken = rotated.getResponse().getCookie("wc_refresh").getValue();
        assertThat(newToken).isNotEqualTo(account.refreshToken());

        // replaying the already-rotated token is treated as theft (grace window is 0 in the test profile)...
        refresh(account.refreshToken()).andExpect(status().isUnauthorized());
        // ...and every session of that user is revoked, including the legitimately rotated one
        refresh(newToken).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRequiresTheCustomHeader() throws Exception {
        Account account = register();

        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("wc_refresh", account.refreshToken())))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        Account account = register();

        mvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("wc_refresh", account.refreshToken()))
                        .header("X-Requested-With", "test"))
                .andExpect(status().isNoContent());

        refresh(account.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutOfAnOlderCookieRevokesItsSuccessorButNotAnotherDevice() throws Exception {
        Account account = register();
        Account other = toAccount(login(account.email(), PASSWORD).andExpect(status().isOk()).andReturn(),
                account.email(), PASSWORD);
        String successor = refresh(account.refreshToken()).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("wc_refresh").getValue();

        mvc.perform(post("/api/auth/logout").cookie(new Cookie("wc_refresh", account.refreshToken()))
                        .header("X-Requested-With", "test")).andExpect(status().isNoContent());

        // Inspect the revoked successor without replaying it (which triggers account-wide reuse detection).
        assertThat(refreshTokens.findByTokenHash(Tokens.sha256Hex(successor)).orElseThrow().isRevoked()).isTrue();
        refresh(other.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void concurrentRefreshAndLogoutCannotLeaveAnActiveSuccessor() throws Exception {
        Account account = register();
        CountDownLatch start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var rotation = workers.submit(() -> {
                start.await();
                return refresh(account.refreshToken()).andReturn();
            });
            var logout = workers.submit(() -> {
                start.await();
                return mvc.perform(post("/api/auth/logout").cookie(new Cookie("wc_refresh", account.refreshToken()))
                        .header("X-Requested-With", "test")).andReturn().getResponse().getStatus();
            });
            start.countDown();
            var result = rotation.get(20, TimeUnit.SECONDS).getResponse();
            assertThat(logout.get(20, TimeUnit.SECONDS)).isEqualTo(204);
            assertThat(result.getStatus()).isIn(200, 401);
            assertThat(jdbc.queryForObject("""
                    select count(*) from refresh_tokens
                    where user_id = ? and revoked_at is null
                    """, Long.class, account.userId())).isZero();
        }
    }

    @Test
    void expiredTokenReplayDoesNotRevokeAnIndependentSession() throws Exception {
        Account account = register();
        Account other = toAccount(login(account.email(), PASSWORD).andExpect(status().isOk()).andReturn(),
                account.email(), PASSWORD);
        jdbc.update("update refresh_tokens set expires_at = now() - interval '1 day', revoked_at = now() where token_hash = ?",
                Tokens.sha256Hex(account.refreshToken()));
        refresh(account.refreshToken()).andExpect(status().isUnauthorized());
        refresh(other.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void repeatedLogoutDoesNotRewriteTheOriginalRevocationTime() throws Exception {
        Account account = register();
        String hash = Tokens.sha256Hex(account.refreshToken());

        mvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("wc_refresh", account.refreshToken()))
                        .header("X-Requested-With", "test"))
                .andExpect(status().isNoContent());

        Instant revokedAt = refreshTokens.findByTokenHash(hash).orElseThrow().getRevokedAt();
        assertThat(revokedAt).isNotNull();

        mvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("wc_refresh", account.refreshToken()))
                        .header("X-Requested-With", "test"))
                .andExpect(status().isNoContent());

        assertThat(refreshTokens.findByTokenHash(hash).orElseThrow().getRevokedAt()).isEqualTo(revokedAt);
    }

    @Test
    void loginSucceedsWithCorrectPasswordAndFailsWithWrongOne() throws Exception {
        Account account = register();

        login(account.email(), PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
        login(account.email(), "wrong-password-123").andExpect(status().isUnauthorized());
        login("nobody-" + System.nanoTime() + "@example.test", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedFailedLoginsAreThrottled() throws Exception {
        Account account = register();

        for (int i = 0; i < 5; i++) {
            login(account.email(), "wrong-password-" + i).andExpect(status().isUnauthorized());
        }
        login(account.email(), PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void changingPasswordSignsOutOtherSessions() throws Exception {
        Account first = register();
        MvcResult secondLogin = login(first.email(), PASSWORD).andExpect(status().isOk()).andReturn();
        Account second = toAccount(secondLogin, first.email(), PASSWORD);

        call(first, post("/api/me/password"), Map.of("currentPassword", "nope-nope-nope",
                "newPassword", "a-brand-new-password")).andExpect(status().isBadRequest());

        MvcResult changed = call(first, post("/api/me/password"), Map.of("currentPassword", PASSWORD,
                "newPassword", "a-brand-new-password")).andExpect(status().isOk()).andReturn();
        Account current = toAccount(changed, first.email(), "a-brand-new-password");

        call(first, get("/api/me"), null).andExpect(status().isUnauthorized());
        call(second, get("/api/me"), null).andExpect(status().isUnauthorized());
        call(current, get("/api/me"), null).andExpect(status().isOk());
        refresh(second.refreshToken()).andExpect(status().isUnauthorized());
        // An obsolete refresh token must not revoke the new session.
        refresh(current.refreshToken()).andExpect(status().isOk());
        login(first.email(), "a-brand-new-password").andExpect(status().isOk());
        login(first.email(), PASSWORD).andExpect(status().isUnauthorized());
    }
}
