package com.whitecat.os.auth;

import com.whitecat.os.common.Role;
import com.whitecat.os.organization.OrganizationDtos.OrganizationDto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 120, message = "Full name must be at most 120 characters")
            String fullName,
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 320, message = "Email is too long")
            String email,
            @NotBlank(message = "Password is required")
            @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
            String password,
            @NotBlank(message = "Organization name is required")
            @Size(max = 120, message = "Organization name must be at most 120 characters")
            String organizationName) {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required") @Size(max = 320) String email,
            @NotBlank(message = "Password is required") @Size(max = 128) String password) {
    }

    public record AcceptInvitationRequest(
            @NotBlank(message = "Invitation token is required") String token,
            @Size(max = 120, message = "Full name must be at most 120 characters") String fullName,
            @NotBlank(message = "Password is required")
            @Size(max = 72, message = "Password must be at most 72 characters")
            String password) {
    }

    public record SwitchOrganizationRequest(@NotNull(message = "Organization is required") UUID organizationId) {
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 120, message = "Full name must be at most 120 characters")
            String fullName) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required") String currentPassword,
            @NotBlank(message = "New password is required")
            @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
            String newPassword) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required") String token,
            @NotBlank(message = "New password is required")
            @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters")
            String newPassword) {
    }

    public record UserDto(UUID id, String email, String fullName) {
    }

    public record MembershipDto(UUID organizationId, String organizationName, Role role) {
    }

    public record MeResponse(UserDto user, OrganizationDto organization, Role role,
                             List<MembershipDto> memberships) {
    }

    public record AuthResponse(String accessToken, String tokenType, long expiresIn, MeResponse me) {
    }
}
