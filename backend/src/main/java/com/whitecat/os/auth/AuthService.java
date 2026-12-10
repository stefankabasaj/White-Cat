package com.whitecat.os.auth;

import com.whitecat.os.auth.AuthDtos.AcceptInvitationRequest;
import com.whitecat.os.auth.AuthDtos.MembershipDto;
import com.whitecat.os.auth.AuthDtos.MeResponse;
import com.whitecat.os.auth.AuthDtos.RegisterRequest;
import com.whitecat.os.auth.AuthDtos.UserDto;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import com.whitecat.os.common.Texts;
import com.whitecat.os.config.AppProperties;
import com.whitecat.os.identity.User;
import com.whitecat.os.identity.UserRepository;
import com.whitecat.os.organization.Invitation;
import com.whitecat.os.organization.InvitationService;
import com.whitecat.os.organization.Membership;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.organization.Organization;
import com.whitecat.os.organization.OrganizationDtos.OrganizationDto;
import com.whitecat.os.organization.OrganizationRepository;
import com.whitecat.os.organization.OrganizationService;
import com.whitecat.os.security.JwtService;
import com.whitecat.os.security.Tokens;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages authentication, session rotation and account changes. */
@Service
public class AuthService {

    private final UserRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final OrganizationService organizationService;
    private final InvitationService invitationService;
    private final RefreshTokenRepository refreshTokens;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle throttle;
    private final AppProperties properties;
    /** Dummy hash used to reduce email enumeration through response timing. */
    private final String dummyHash;

    public AuthService(UserRepository users, MembershipRepository memberships,
                       OrganizationRepository organizations, OrganizationService organizationService,
                       InvitationService invitationService, RefreshTokenRepository refreshTokens,
                       JwtService jwtService, PasswordEncoder passwordEncoder, LoginThrottle throttle,
                       AppProperties properties) {
        this.users = users;
        this.memberships = memberships;
        this.organizations = organizations;
        this.organizationService = organizationService;
        this.invitationService = invitationService;
        this.refreshTokens = refreshTokens;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public record Session(String accessToken, long expiresIn, String refreshToken, MeResponse me) {
    }

    /** Count every registration attempt per client address. */
    private static final String REGISTER_KEY = "|register";
    /** Account-wide limit multiplier for distributed login attempts. */
    private static final int ACCOUNT_LIMIT_FACTOR = 5;

    @Transactional
    public Session register(RegisterRequest request, String clientAddress) {
        String registerKey = clientAddress + REGISTER_KEY;
        throttle.check(registerKey, properties.throttle().registerAttempts());
        throttle.recordFailure(registerKey);
        PasswordPolicy.requireAcceptable(request.password());
        String email = Texts.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = users.save(new User(email, passwordEncoder.encode(request.password()),
                request.fullName().trim()));
        Organization organization = organizationService.create(request.organizationName(), user.getId());
        user.setLastLoginAt(Instant.now());
        return startSession(user, organization.getId());
    }

    @Transactional
    public Session login(String rawEmail, String password, String clientAddress) {
        String email = Texts.normalizeEmail(rawEmail);
        String throttleKey = clientAddress + "|" + email;
        String accountKey = "account|" + email;
        throttle.check(throttleKey);
        throttle.check(accountKey, throttle.maxAttempts() * ACCOUNT_LIMIT_FACTOR);

        Optional<User> found = users.findByEmail(email);
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        // Reject passwords beyond BCrypt's 72-byte limit.
        boolean passwordMatches = PasswordPolicy.fitsBcrypt(password) && passwordEncoder.matches(password, hash);
        if (!passwordMatches || found.isEmpty() || !found.get().isEnabled()) {
            throttle.recordFailure(throttleKey);
            throttle.recordFailure(accountKey);
            throw ApiException.unauthorized("Invalid email or password");
        }
        throttle.reset(throttleKey);

        User user = found.get();
        Membership membership = memberships.findByUserIdOrderByCreatedAtAsc(user.getId()).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.forbidden("This account does not belong to any organization"));
        user.setLastLoginAt(Instant.now());
        return startSession(user, membership.getOrganizationId());
    }

    /** Commit token revocation even when reuse detection returns 401. */
    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.unauthorized("Session expired");
        }
        String hash = Tokens.sha256Hex(rawToken);
        UUID userId = refreshTokens.findUserIdByTokenHash(hash)
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        // Lock the user before loading token state, in the same order as password changes.
        User user = users.findForCredentialChange(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        RefreshToken stored = refreshTokens.findByTokenHash(hash)
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        Instant now = Instant.now();
        if (!user.getCredentialVersion().equals(stored.getCredentialVersion())
                || !stored.getExpiresAt().isAfter(now)) {
            throw ApiException.unauthorized("Session expired");
        }

        if (stored.isRevoked()) {
            boolean concurrentTabRace = stored.getRevokedAt().isAfter(now.minus(properties.jwt().refreshReuseGrace()));
            if (!concurrentTabRace) {
                refreshTokens.revokeForCredentialVersion(stored.getUserId(), stored.getCredentialVersion(), now);
            }
            throw ApiException.unauthorized("Session expired");
        }

        UUID organizationId = stored.getOrganizationId();
        if (!memberships.existsByUserIdAndOrganizationId(user.getId(), organizationId)) {
            // Fall back to an organization the user can still access.
            organizationId = memberships.findByUserIdOrderByCreatedAtAsc(user.getId()).stream()
                    .findFirst()
                    .map(Membership::getOrganizationId)
                    .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        }
        // Only one concurrent refresh may rotate this token.
        if (refreshTokens.revokeIfActive(stored.getId(), now) == 0) {
            throw ApiException.unauthorized("Session expired");
        }
        return startSession(user, organizationId, stored.getFamilyId());
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String hash = Tokens.sha256Hex(rawToken);
        refreshTokens.findUserIdByTokenHash(hash).ifPresent(userId -> {
            // Serialize with refresh so a just-issued successor is also revoked.
            if (users.findForCredentialChange(userId).isEmpty()) return;
            refreshTokens.findByTokenHash(hash)
                    .filter(token -> token.getExpiresAt().isAfter(Instant.now()))
                    .ifPresent(token -> refreshTokens.revokeFamily(userId, token.getFamilyId(), Instant.now()));
        });
    }

    @Transactional
    public Session switchOrganization(CurrentUser actor, UUID organizationId, String currentRefreshToken) {
        // Return 404 to avoid exposing organization IDs.
        if (!memberships.existsByUserIdAndOrganizationId(actor.userId(), organizationId)) {
            throw ApiException.notFound("Organization");
        }
        User user = users.findForCredentialChange(actor.userId())
                .filter(User::isEnabled)
                .filter(account -> account.getCredentialVersion().equals(actor.credentialVersion()))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (currentRefreshToken == null || currentRefreshToken.isBlank()) {
            return startSession(user, organizationId);
        }
        RefreshToken current = refreshTokens.findByTokenHash(Tokens.sha256Hex(currentRefreshToken))
                .filter(token -> token.getUserId().equals(actor.userId()))
                .filter(token -> token.getCredentialVersion().equals(user.getCredentialVersion()))
                .filter(token -> !token.isRevoked() && token.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        refreshTokens.revokeFamily(user.getId(), current.getFamilyId(), Instant.now());
        return startSession(user, organizationId, current.getFamilyId());
    }

    @Transactional
    public Session acceptInvitation(AcceptInvitationRequest request, String clientAddress) {
        Invitation invitation = invitationService.requirePending(request.token());
        String throttleKey = clientAddress + "|invite|" + invitation.getEmail();
        throttle.check(throttleKey);

        Optional<User> existing = users.findByEmail(invitation.getEmail());
        User user;
        if (existing.isPresent()) {
            user = existing.get();
            if (!user.isEnabled() || !PasswordPolicy.fitsBcrypt(request.password())
                    || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throttle.recordFailure(throttleKey);
                // Use 400 so the client preserves the current session.
                throw ApiException.badRequest("INVALID_CREDENTIALS",
                        "Incorrect password for the existing account");
            }
            throttle.reset(throttleKey);
        } else {
            if (request.fullName() == null || request.fullName().isBlank()) {
                throw ApiException.badRequest("FULL_NAME_REQUIRED", "Full name is required");
            }
            PasswordPolicy.requireAcceptable(request.password());
            user = users.save(new User(invitation.getEmail(), passwordEncoder.encode(request.password()),
                    request.fullName().trim()));
        }
        Membership membership = invitationService.accept(invitation, user.getId());
        user.setLastLoginAt(Instant.now());
        return startSession(user, membership.getOrganizationId());
    }

    @Transactional
    public Session changePassword(CurrentUser actor, String currentPassword, String newPassword) {
        User user = users.findForCredentialChange(actor.userId())
                .filter(User::isEnabled)
                .filter(account -> account.getCredentialVersion().equals(actor.credentialVersion()))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (!PasswordPolicy.fitsBcrypt(currentPassword)
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_CURRENT_PASSWORD", "Current password is incorrect");
        }
        PasswordPolicy.requireAcceptable(newPassword);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        // Rotate the credential version and revoke old refresh tokens before starting a new session.
        refreshTokens.revokeAllForUser(user.getId(), Instant.now());
        return startSession(user, actor.organizationId());
    }

    @Transactional
    public MeResponse updateProfile(CurrentUser actor, String fullName) {
        User user = users.findById(actor.userId()).orElseThrow(() -> ApiException.notFound("User"));
        user.setFullName(fullName.trim());
        return buildMe(user, actor.organizationId());
    }

    @Transactional(readOnly = true)
    public MeResponse me(CurrentUser actor) {
        User user = users.findById(actor.userId()).orElseThrow(() -> ApiException.notFound("User"));
        return buildMe(user, actor.organizationId());
    }

    private Session startSession(User user, UUID organizationId) {
        return startSession(user, organizationId, UUID.randomUUID());
    }

    private Session startSession(User user, UUID organizationId, UUID familyId) {
        MeResponse me = buildMe(user, organizationId);
        String accessToken = jwtService.createAccessToken(user.getId(), organizationId, user.getCredentialVersion());
        String refreshToken = Tokens.newOpaqueToken();
        refreshTokens.save(new RefreshToken(user.getId(), organizationId, user.getCredentialVersion(), familyId,
                Tokens.sha256Hex(refreshToken),
                Instant.now().plus(properties.jwt().refreshTtl())));
        return new Session(accessToken, jwtService.accessTtlSeconds(), refreshToken, me);
    }

    private MeResponse buildMe(User user, UUID organizationId) {
        List<Membership> userMemberships = memberships.findByUserIdOrderByCreatedAtAsc(user.getId());
        Map<UUID, Organization> orgs = organizations
                .findAllById(userMemberships.stream().map(Membership::getOrganizationId).toList())
                .stream().collect(Collectors.toMap(Organization::getId, Function.identity()));

        Role role = userMemberships.stream()
                .filter(m -> m.getOrganizationId().equals(organizationId))
                .findFirst()
                .map(Membership::getRole)
                .orElseThrow(() -> ApiException.forbidden("You are not a member of this organization"));
        Organization active = orgs.get(organizationId);
        List<MembershipDto> membershipDtos = userMemberships.stream()
                .map(m -> new MembershipDto(m.getOrganizationId(), orgs.get(m.getOrganizationId()).getName(),
                        m.getRole()))
                .toList();
        return new MeResponse(new UserDto(user.getId(), user.getEmail(), user.getFullName()),
                OrganizationDto.from(active), role, membershipDtos);
    }
}
