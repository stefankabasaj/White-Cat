package com.whitecat.os.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class PasswordResetIT extends AbstractIntegrationTest {

    private static final String NEW_PASSWORD = "brand-new-password-1";

    private String issue(Account admin, Account target) throws Exception {
        JsonNode body = read(call(admin, post("/api/organization/members/" + target.userId() + "/password-reset"), null)
                .andExpect(status().isOk()));
        String url = body.get("resetUrl").asText();
        return url.substring(url.indexOf("token=") + "token=".length());
    }

    private ResultActions redeem(String token, String password) throws Exception {
        return call(null, post("/api/auth/reset-password"), Map.of("token", token, "newPassword", password));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private Account addMember(Account owner, String role) throws Exception {
        String email = uniqueEmail();
        return acceptAsNewUser(invite(owner, email, role), email);
    }

    @Test
    void adminIssuedLinkResetsThePasswordOnceAndSignsTheUserOutEverywhere() throws Exception {
        Account owner = register();
        Account member = addMember(owner, "MEMBER");
        String token = issue(owner, member);

        redeem(token, NEW_PASSWORD).andExpect(status().isNoContent());
        call(member, get("/api/me"), null).andExpect(status().isUnauthorized());

        login(member.email(), PASSWORD).andExpect(status().isUnauthorized());
        login(member.email(), NEW_PASSWORD).andExpect(status().isOk());
        // the member's earlier refresh token no longer works
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "test")
                .cookie(new Cookie("wc_refresh", member.refreshToken()))).andExpect(status().isUnauthorized());
        // single use
        redeem(token, "another-new-password-2").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_LINK"));
    }

    @Test
    void unknownTokensAndWeakPasswordsAreRejectedAndAWeakAttemptDoesNotBurnTheLink() throws Exception {
        Account owner = register();
        Account member = addMember(owner, "MEMBER");
        String token = issue(owner, member);

        redeem("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_LINK"));
        redeem(token, "short").andExpect(status().isBadRequest());
        redeem(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void issuingANewLinkClosesTheOldOne() throws Exception {
        Account owner = register();
        Account member = addMember(owner, "MEMBER");
        String first = issue(owner, member);
        String second = issue(owner, member);

        redeem(first, NEW_PASSWORD).andExpect(status().isBadRequest());
        redeem(second, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void onlyHigherRolesMayIssueAndNeverForThemselvesOrForOtherOrganizations() throws Exception {
        Account owner = register();
        Account admin = addMember(owner, "ADMIN");
        Account member = addMember(owner, "MEMBER");
        Account stranger = register();

        // an admin cannot reset the owner or another admin, nor themselves
        call(admin, post("/api/organization/members/" + owner.userId() + "/password-reset"), null)
                .andExpect(status().isForbidden());
        call(admin, post("/api/organization/members/" + admin.userId() + "/password-reset"), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("USE_CHANGE_PASSWORD"));
        // the owner can reset an admin; an admin can reset a member
        issue(owner, admin);
        issue(admin, member);
        // plain members cannot issue at all
        call(member, post("/api/organization/members/" + admin.userId() + "/password-reset"), null)
                .andExpect(status().isForbidden());
        // people outside the organization look like they do not exist
        call(owner, post("/api/organization/members/" + stranger.userId() + "/password-reset"), null)
                .andExpect(status().isNotFound());
        // no authentication, no link
        call(null, post("/api/organization/members/" + member.userId() + "/password-reset"), null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anAccountThatBelongsToAnotherOrganizationCannotBeResetByAnAdmin() throws Exception {
        Account ownerA = register();
        Account ownerB = register();
        Account shared = addMember(ownerA, "MEMBER");
        String token = invite(ownerB, shared.email(), "MEMBER");
        mvc.perform(post("/api/auth/accept-invitation").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("token", token, "password", PASSWORD))))
                .andExpect(status().isOk());

        call(ownerA, post("/api/organization/members/" + shared.userId() + "/password-reset"), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MULTI_ORGANIZATION_ACCOUNT"));
        call(ownerB, post("/api/organization/members/" + shared.userId() + "/password-reset"), null)
                .andExpect(status().isConflict());
        // the password is untouched
        login(shared.email(), PASSWORD).andExpect(status().isOk());
    }
    @Test
    void issuedLinkCannotResetAccountAfterJoiningAnotherOrganization() throws Exception {
        Account owner = register();
        Account member = addMember(owner, "MEMBER");
        String resetToken = issue(owner, member);
        Account otherOwner = register();
        String invitation = invite(otherOwner, member.email(), "MEMBER");
        call(null, post("/api/auth/accept-invitation"), Map.of("token", invitation, "password", PASSWORD))
                .andExpect(status().isOk());
        redeem(resetToken, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_LINK"));
        login(member.email(), PASSWORD).andExpect(status().isOk());
    }
}
