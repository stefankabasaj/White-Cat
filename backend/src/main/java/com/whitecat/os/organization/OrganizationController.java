package com.whitecat.os.organization;

import com.whitecat.os.auth.PasswordResetService;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.organization.OrganizationDtos.ChangeRoleRequest;
import com.whitecat.os.organization.OrganizationDtos.CreatedInvitation;
import com.whitecat.os.organization.OrganizationDtos.InvitationView;
import com.whitecat.os.organization.OrganizationDtos.InviteRequest;
import com.whitecat.os.organization.OrganizationDtos.OrganizationDto;
import com.whitecat.os.organization.OrganizationDtos.UpdateOrganizationRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organization")
public class OrganizationController {

    private final OrganizationService organizationService;
    private final MemberService memberService;
    private final InvitationService invitationService;
    private final PasswordResetService passwordResetService;

    public OrganizationController(OrganizationService organizationService, MemberService memberService,
                                  InvitationService invitationService, PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
        this.organizationService = organizationService;
        this.memberService = memberService;
        this.invitationService = invitationService;
    }

    @GetMapping
    public OrganizationDto current(@AuthenticationPrincipal CurrentUser user) {
        return OrganizationDto.from(organizationService.get(user.organizationId()));
    }

    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizationDto update(@AuthenticationPrincipal CurrentUser user,
                                  @Valid @RequestBody UpdateOrganizationRequest request) {
        return OrganizationDto.from(organizationService.update(user, request.name(), request.currency()));
    }

    @GetMapping("/members")
    public List<MemberView> members(@AuthenticationPrincipal CurrentUser user) {
        return memberService.list(user.organizationId());
    }

    @PatchMapping("/members/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public MemberView changeRole(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID userId,
                                 @Valid @RequestBody ChangeRoleRequest request) {
        return memberService.changeRole(user, userId, request.role());
    }

    /** Admins remove others; any member may remove themselves. Authorization is enforced in the service. */
    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID userId) {
        memberService.remove(user, userId);
    }

    /** Admin-issued, single-use link; the service enforces role and single-organization rules. */
    @PostMapping("/members/{userId}/password-reset")
    @PreAuthorize("hasRole('ADMIN')")
    public PasswordResetService.IssuedReset issuePasswordReset(@AuthenticationPrincipal CurrentUser user,
                                                               @PathVariable UUID userId) {
        return passwordResetService.issue(user, userId);
    }

    @GetMapping("/invitations")
    @PreAuthorize("hasRole('ADMIN')")
    public List<InvitationView> invitations(@AuthenticationPrincipal CurrentUser user) {
        return invitationService.listOpen(user.organizationId());
    }

    @PostMapping("/invitations")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedInvitation invite(@AuthenticationPrincipal CurrentUser user,
                                    @Valid @RequestBody InviteRequest request) {
        return invitationService.create(user, request.email(), request.role());
    }

    @DeleteMapping("/invitations/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeInvitation(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        invitationService.revoke(user, id);
    }
}
