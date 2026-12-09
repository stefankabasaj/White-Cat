package com.whitecat.os.organization;

import com.whitecat.os.common.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record OrganizationDto(UUID id, String name, String slug, String currency) {
        public static OrganizationDto from(Organization o) {
            return new OrganizationDto(o.getId(), o.getName(), o.getSlug(), o.getCurrency());
        }
    }

    public record UpdateOrganizationRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 120, message = "Name must be at most 120 characters")
            String name,
            @Pattern(regexp = "^[A-Z]{3}$", message = "Use a 3-letter ISO currency code, e.g. USD")
            String currency) {
    }

    public record ChangeRoleRequest(@NotNull(message = "Role is required") Role role) {
    }

    public record InviteRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 320, message = "Email is too long")
            String email,
            @NotNull(message = "Role is required") Role role) {
    }

    public record InvitationView(UUID id, String email, Role role, Invitation.Status status,
                                 Instant createdAt, Instant expiresAt) {
        public static InvitationView from(Invitation i, Instant now) {
            return new InvitationView(i.getId(), i.getEmail(), i.getRole(), i.status(now),
                    i.getCreatedAt(), i.getExpiresAt());
        }
    }

    /** The accept link contains the one-time token and is returned only at creation. */
    public record CreatedInvitation(InvitationView invitation, String acceptUrl) {
    }

    public record InvitationLookup(String organizationName, String email, Role role, boolean accountExists) {
    }
}
