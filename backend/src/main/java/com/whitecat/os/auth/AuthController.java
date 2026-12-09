package com.whitecat.os.auth;

import com.whitecat.os.auth.AuthDtos.AcceptInvitationRequest;
import com.whitecat.os.auth.AuthDtos.AuthResponse;
import com.whitecat.os.auth.AuthDtos.LoginRequest;
import com.whitecat.os.auth.AuthDtos.RegisterRequest;
import com.whitecat.os.auth.AuthDtos.ResetPasswordRequest;
import com.whitecat.os.auth.AuthDtos.SwitchOrganizationRequest;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.organization.InvitationService;
import com.whitecat.os.organization.OrganizationDtos.InvitationLookup;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** Browsers cannot attach a custom header cross-site without a CORS preflight, which we do not allow. */
    static final String CSRF_HEADER = "X-Requested-With";

    private final AuthService authService;
    private final InvitationService invitationService;
    private final RefreshCookieFactory cookies;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, InvitationService invitationService,
                          RefreshCookieFactory cookies, PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
        this.authService = authService;
        this.invitationService = invitationService;
        this.cookies = cookies;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest http) {
        return respond(HttpStatus.CREATED, authService.register(request, http.getRemoteAddr()));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletRequest http) {
        return respond(HttpStatus.OK, authService.login(request.email(), request.password(), http.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name = RefreshCookieFactory.NAME, required = false) String token,
                                     @RequestHeader(name = CSRF_HEADER, required = false) String csrf) {
        requireCsrfHeader(csrf);
        try {
            return respond(HttpStatus.OK, authService.refresh(token));
        } catch (ApiException e) {
            // a failed refresh also drops the dead cookie
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(e.getStatus(), e.getMessage());
            problem.setTitle(e.getStatus().getReasonPhrase());
            problem.setProperty("code", e.getCode());
            return ResponseEntity.status(e.getStatus())
                    .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                    .body(problem);
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = RefreshCookieFactory.NAME, required = false) String token,
                                       @RequestHeader(name = CSRF_HEADER, required = false) String csrf) {
        requireCsrfHeader(csrf);
        authService.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    @GetMapping("/invitations/lookup")
    public InvitationLookup lookupInvitation(@RequestParam String token) {
        return invitationService.lookup(token);
    }

    @PostMapping("/accept-invitation")
    public ResponseEntity<AuthResponse> acceptInvitation(@Valid @RequestBody AcceptInvitationRequest request,
                                                         HttpServletRequest http) {
        return respond(HttpStatus.OK, authService.acceptInvitation(request, http.getRemoteAddr()));
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        passwordResetService.redeem(request.token(), request.newPassword(), http.getRemoteAddr());
    }

    /** Requires a valid access token (not in the public list); issues a session for another organization. */
    @PostMapping("/switch-organization")
    public ResponseEntity<AuthResponse> switchOrganization(
            @AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody SwitchOrganizationRequest request,
            @CookieValue(name = RefreshCookieFactory.NAME, required = false) String token) {
        return respond(HttpStatus.OK, authService.switchOrganization(user, request.organizationId(), token));
    }

    private ResponseEntity<AuthResponse> respond(HttpStatus status, AuthService.Session session) {
        AuthResponse body = new AuthResponse(session.accessToken(), "Bearer", session.expiresIn(), session.me());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.create(session.refreshToken()).toString())
                .body(body);
    }

    private static void requireCsrfHeader(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.forbidden("Missing required request header");
        }
    }
}
