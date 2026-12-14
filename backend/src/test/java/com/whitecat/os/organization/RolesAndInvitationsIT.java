package com.whitecat.os.organization;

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
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class RolesAndInvitationsIT extends AbstractIntegrationTest {

    @Test
    void organizationCurrencyMustBeRecognized() throws Exception {
        Account owner = register();

        call(owner, patch("/api/organization"), Map.of("name", "Example", "currency", "ZZZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENCY"));

        call(owner, patch("/api/organization"), Map.of("name", "Example", "currency", "EUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("EUR"));
    }

    @Test
    void invitedViewerCanReadButNotWrite() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        String token = invite(owner, email, "VIEWER");

        mvc.perform(get("/api/auth/invitations/lookup").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.accountExists").value(false));

        Account viewer = acceptAsNewUser(token, email);
        assertThat(viewer.organizationId()).isEqualTo(owner.organizationId());

        createCompany(owner, "Visible Co", "CLIENT");
        JsonNode list = read(call(viewer, get("/api/crm/companies"), null).andExpect(status().isOk()));
        assertThat(list.get("totalItems").asInt()).isEqualTo(1);

        call(viewer, post("/api/crm/companies"), Map.of("name", "Nope", "type", "CLIENT"))
                .andExpect(status().isForbidden());
        call(viewer, post("/api/organization/invitations"), Map.of("email", uniqueEmail(), "role", "VIEWER"))
                .andExpect(status().isForbidden());
        call(viewer, get("/api/organization/invitations"), null).andExpect(status().isForbidden());
        call(viewer, get("/api/audit-log"), null).andExpect(status().isForbidden());
    }

    @Test
    void invitationCanOnlyBeUsedOnce() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        String token = invite(owner, email, "MEMBER");
        acceptAsNewUser(token, email);

        mvc.perform(post("/api/auth/accept-invitation").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("token", token, "fullName", "Again",
                                "password", PASSWORD))))
                .andExpect(status().isGone());
    }

    @Test
    void revokedInvitationCannotBeAccepted() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        String token = invite(owner, email, "MEMBER");
        JsonNode open = read(call(owner, get("/api/organization/invitations"), null).andExpect(status().isOk()));
        call(owner, delete("/api/organization/invitations/" + open.get(0).get("id").asText()), null)
                .andExpect(status().isNoContent());
        call(null, post("/api/auth/accept-invitation"),
                Map.of("token", token, "fullName", "Invited User", "password", PASSWORD))
                .andExpect(status().isGone());
        assertThat(read(call(owner, get("/api/organization/members"), null))).hasSize(1);
    }

    @Test
    void seatLimitOfTheFreePlanIsEnforcedIncludingPendingInvitations() throws Exception {
        Account owner = register();
        invite(owner, uniqueEmail(), "MEMBER");
        invite(owner, uniqueEmail(), "MEMBER");

        // free plan = 3 seats: 1 member + 2 pending invitations
        call(owner, post("/api/organization/invitations"), Map.of("email", uniqueEmail(), "role", "MEMBER"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT"));

        JsonNode sub = read(call(owner, get("/api/billing/subscription"), null).andExpect(status().isOk()));
        assertThat(sub.get("plan").asText()).isEqualTo("FREE");
        assertThat(sub.get("seatLimit").asInt()).isEqualTo(3);
        assertThat(sub.get("pendingInvitations").asInt()).isEqualTo(2);
    }

    @Test
    void duplicatePendingInvitationIsRejectedAndRevokingFreesTheSeat() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        invite(owner, email, "MEMBER");

        call(owner, post("/api/organization/invitations"), Map.of("email", email, "role", "MEMBER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVITATION_EXISTS"));

        JsonNode open = read(call(owner, get("/api/organization/invitations"), null).andExpect(status().isOk()));
        String id = open.get(0).get("id").asText();
        call(owner, delete("/api/organization/invitations/" + id), null).andExpect(status().isNoContent());

        invite(owner, email, "MEMBER"); // allowed again after revoking
    }

    @Test
    void anOrganizationAlwaysKeepsAnOwner() throws Exception {
        Account owner = register();

        call(owner, delete("/api/organization/members/" + owner.userId()), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER"));
        call(owner, patch("/api/organization/members/" + owner.userId()), Map.of("role", "ADMIN"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER"));
    }

    @Test
    void adminsCannotTouchOwnersOrGrantOwnership() throws Exception {
        Account owner = register();
        String adminEmail = uniqueEmail();
        Account admin = acceptAsNewUser(invite(owner, adminEmail, "ADMIN"), adminEmail);

        call(admin, patch("/api/organization/members/" + owner.userId()), Map.of("role", "VIEWER"))
                .andExpect(status().isForbidden());
        call(admin, patch("/api/organization/members/" + admin.userId()), Map.of("role", "OWNER"))
                .andExpect(status().isForbidden());
        call(admin, delete("/api/organization/members/" + owner.userId()), null)
                .andExpect(status().isForbidden());
    }

    @Test
    void removedMembersLoseAccessImmediately() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, email, "MEMBER"), email);
        call(member, get("/api/crm/companies"), null).andExpect(status().isOk());

        call(owner, delete("/api/organization/members/" + member.userId()), null)
                .andExpect(status().isNoContent());

        // same, still-unexpired access token: the membership check happens on every request
        call(member, get("/api/crm/companies"), null).andExpect(status().isUnauthorized());
    }

    @Test
    void roleChangesTakeEffectWithoutANewToken() throws Exception {
        Account owner = register();
        String email = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, email, "MEMBER"), email);
        call(member, post("/api/crm/companies"), Map.of("name", "Allowed", "type", "CLIENT"))
                .andExpect(status().isCreated());

        call(owner, patch("/api/organization/members/" + member.userId()), Map.of("role", "VIEWER"))
                .andExpect(status().isOk());

        call(member, post("/api/crm/companies"), Map.of("name", "Now denied", "type", "CLIENT"))
                .andExpect(status().isForbidden());
    }

    @Test
    void existingUserCanJoinASecondOrganizationAndSwitch() throws Exception {
        Account ownerA = register("Org A");
        Account ownerB = register("Org B");
        String token = invite(ownerA, ownerB.email(), "MEMBER");

        // the invitee already has an account, so accepting verifies their password
        var result = mvc.perform(post("/api/auth/accept-invitation").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("token", token, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        Account inA = toAccount(result, ownerB.email(), PASSWORD);
        assertThat(inA.organizationId()).isEqualTo(ownerA.organizationId());

        JsonNode me = read(call(inA, get("/api/me"), null).andExpect(status().isOk()));
        assertThat(me.get("memberships").size()).isEqualTo(2);

        var switched = call(inA, post("/api/auth/switch-organization"),
                Map.of("organizationId", ownerB.organizationId().toString()))
                .andExpect(status().isOk()).andReturn();
        Account inB = toAccount(switched, ownerB.email(), PASSWORD);
        assertThat(inB.organizationId()).isEqualTo(ownerB.organizationId());
        assertThat(read(call(inB, get("/api/me"), null)).get("role").asText()).isEqualTo("OWNER");
    }
}
