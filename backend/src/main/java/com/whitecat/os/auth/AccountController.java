package com.whitecat.os.auth;

import com.whitecat.os.auth.AuthDtos.AuthResponse;
import com.whitecat.os.auth.AuthDtos.ChangePasswordRequest;
import com.whitecat.os.auth.AuthDtos.MeResponse;
import com.whitecat.os.auth.AuthDtos.UpdateProfileRequest;
import com.whitecat.os.common.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class AccountController {

    private final AuthService authService;
    private final RefreshCookieFactory cookies;

    public AccountController(AuthService authService, RefreshCookieFactory cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal CurrentUser user) {
        return authService.me(user);
    }

    @PatchMapping
    public MeResponse updateProfile(@AuthenticationPrincipal CurrentUser user,
                                    @Valid @RequestBody UpdateProfileRequest request) {
        return authService.updateProfile(user, request.fullName());
    }

    /** Revokes existing refresh tokens and returns a new session. Issued access tokens expire normally. */
    @PostMapping("/password")
    public ResponseEntity<AuthResponse> changePassword(@AuthenticationPrincipal CurrentUser user,
                                                       @Valid @RequestBody ChangePasswordRequest request) {
        AuthService.Session session = authService.changePassword(user, request.currentPassword(),
                request.newPassword());
        AuthResponse body = new AuthResponse(session.accessToken(), "Bearer", session.expiresIn(), session.me());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.create(session.refreshToken()).toString())
                .body(body);
    }
}
