package com.whitecat.os.auth;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import com.whitecat.os.config.AppProperties;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.Membership;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.organization.OrganizationRepository;
import com.whitecat.os.security.Tokens;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues and redeems single-use password reset links within one organization. */
@Service
public class PasswordResetService {

    static final Duration TTL = Duration.ofHours(2);

    public record IssuedReset(String resetUrl, Instant expiresAt) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle throttle;
    private final AuditService audit;
    private final AppProperties properties;

    public PasswordResetService(NamedParameterJdbcTemplate jdbc, UserRepository users,
                                MembershipRepository memberships, OrganizationRepository organizations,
                                RefreshTokenRepository refreshTokens,
                                PasswordEncoder passwordEncoder, LoginThrottle throttle, AuditService audit,
                                AppProperties properties) {
        this.jdbc = jdbc;
        this.users = users;
        this.memberships = memberships;
        this.organizations = organizations;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.audit = audit;
        this.properties = properties;
    }

    @Transactional
    public IssuedReset issue(CurrentUser actor, UUID targetUserId) {
        if (targetUserId.equals(actor.userId())) {
            throw ApiException.badRequest("USE_CHANGE_PASSWORD", "Use Change password in your own settings");
        }
        organizations.lockMembershipChanges(actor.organizationId());
        Role issuerRole = memberships.findEnabledPrincipal(actor.userId(), actor.organizationId())
                .filter(principal -> principal.credentialVersion().equals(actor.credentialVersion()))
                .map(CurrentUser::role).filter(role -> role.atLeast(Role.ADMIN))
                .orElseThrow(() -> ApiException.forbidden("Only admins can issue reset links"));
        // Return 404 for targets outside this organization.
        Membership target = memberships.findByUserIdAndOrganizationId(targetUserId, actor.organizationId())
                .orElseThrow(() -> ApiException.notFound("Member"));
        if (target.getRole().atLeast(issuerRole)) {
            throw ApiException.forbidden("You can only reset the password of someone with a lower role than yours");
        }
        List<Membership> all = memberships.findByUserIdOrderByCreatedAtAsc(targetUserId);
        if (all.size() > 1) {
            throw ApiException.conflict("MULTI_ORGANIZATION_ACCOUNT",
                    "This person belongs to other organizations too, so only they can change their password");
        }
        User user = users.findForCredentialChange(targetUserId).filter(User::isEnabled)
                .orElseThrow(() -> ApiException.notFound("Member"));

        Instant now = Instant.now();
        Instant expires = now.plus(TTL);
        String token = Tokens.newOpaqueToken();
        jdbc.update("update password_resets set closed_at = :now where user_id = :user and closed_at is null",
                new MapSqlParameterSource("now", java.sql.Timestamp.from(now)).addValue("user", targetUserId));
        jdbc.update("""
                insert into password_resets (id, user_id, organization_id, token_hash, created_by,
                                             created_at, expires_at, credential_version)
                values (:id, :user, :org, :hash, :actor, :now, :expires, :version)
                """, new MapSqlParameterSource("id", UUID.randomUUID()).addValue("user", targetUserId)
                .addValue("org", actor.organizationId()).addValue("hash", Tokens.sha256Hex(token))
                .addValue("actor", actor.userId()).addValue("now", java.sql.Timestamp.from(now))
                .addValue("expires", java.sql.Timestamp.from(expires))
                .addValue("version", user.getCredentialVersion()));
        audit.record(actor.organizationId(), actor.userId(), "user.password_reset_issued", "user", targetUserId,
                "Issued a password reset link for " + user.getEmail());
        return new IssuedReset(properties.frontendBaseUrl() + "/reset-password?token=" + token, expires);
    }

    @Transactional
    public void redeem(String token, String newPassword, String clientAddress) {
        String throttleKey = clientAddress + "|reset";
        throttle.check(throttleKey);
        PasswordPolicy.requireAcceptable(newPassword);

        var rows = jdbc.queryForList("""
                select id, user_id, organization_id, created_by, credential_version from password_resets
                where token_hash = :hash and closed_at is null and expires_at > now()
                """, new MapSqlParameterSource("hash", Tokens.sha256Hex(token == null ? "" : token)));
        if (rows.isEmpty()) {
            throttle.recordFailure(throttleKey);
            throw invalid();
        }
        UUID id = (UUID) rows.get(0).get("id");
        UUID userId = (UUID) rows.get(0).get("user_id");
        UUID orgId = (UUID) rows.get(0).get("organization_id");
        UUID issuerId = (UUID) rows.get(0).get("created_by");
        UUID credentialVersion = (UUID) rows.get(0).get("credential_version");
        // Serialize with membership changes in the issuing organization, then recheck authorization.
        organizations.lockMembershipChanges(orgId);
        List<Membership> currentMemberships = memberships.findByUserIdOrderByCreatedAtAsc(userId);
        Membership issuer = memberships.findByUserIdAndOrganizationId(issuerId, orgId)
                .filter(member -> member.getRole().atLeast(Role.ADMIN))
                .orElseThrow(PasswordResetService::invalid);
        if (currentMemberships.size() != 1
                || !currentMemberships.getFirst().getOrganizationId().equals(orgId)
                || currentMemberships.getFirst().getRole().atLeast(issuer.getRole())
                || users.findById(issuerId).filter(User::isEnabled).isEmpty()) {
            throw invalid();
        }
        // A link issued before a password change cannot reset the new password.
        User user = users.findForCredentialChange(userId).filter(User::isEnabled)
                .filter(account -> account.getCredentialVersion().equals(credentialVersion))
                .orElseThrow(PasswordResetService::invalid);
        // Only one concurrent redemption may close the link.
        int closed = jdbc.update("update password_resets set closed_at = now() where id = :id and closed_at is null and expires_at > now()",
                new MapSqlParameterSource("id", id));
        if (closed == 0) {
            throttle.recordFailure(throttleKey);
            throw invalid();
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokens.revokeAllForUser(userId, Instant.now());
        throttle.reset(throttleKey);
        audit.record(orgId, userId, "user.password_reset_used", "user", userId, "Password was reset with a link");
    }

    private static ApiException invalid() {
        return ApiException.badRequest("INVALID_RESET_LINK", "This reset link is invalid, expired or already used");
    }
}
