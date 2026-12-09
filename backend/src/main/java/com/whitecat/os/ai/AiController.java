package com.whitecat.os.ai;

import com.whitecat.os.ai.AiDtos.AiActionView;
import com.whitecat.os.ai.AiDtos.AiRequestView;
import com.whitecat.os.ai.AiDtos.AiStatus;
import com.whitecat.os.ai.AiDtos.AskRequest;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Read history: any member (VIEWER+). Ask, approve and reject: MEMBER+. Requests are shared within the organization. */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @GetMapping("/status")
    public AiStatus status(@AuthenticationPrincipal CurrentUser user) {
        return aiService.status(user.organizationId());
    }

    @GetMapping("/requests")
    public PageResponse<AiRequestView> list(@AuthenticationPrincipal CurrentUser user,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return aiService.list(user.organizationId(), page, size);
    }

    @PostMapping("/requests")
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public AiRequestView ask(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody AskRequest request) {
        return aiService.ask(user, request.prompt());
    }

    @PostMapping("/actions/{id}/approve")
    @PreAuthorize("hasRole('MEMBER')")
    public AiActionView approve(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return aiService.approve(user, id);
    }

    @PostMapping("/actions/{id}/reject")
    @PreAuthorize("hasRole('MEMBER')")
    public AiActionView reject(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return aiService.reject(user, id);
    }
}
