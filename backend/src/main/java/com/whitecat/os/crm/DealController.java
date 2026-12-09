package com.whitecat.os.crm;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.crm.CrmDtos.BoardColumn;
import com.whitecat.os.crm.CrmDtos.DealRequest;
import com.whitecat.os.crm.CrmDtos.DealView;
import com.whitecat.os.crm.CrmDtos.MoveDealRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/crm/deals")
public class DealController {

    private final DealService dealService;

    public DealController(DealService dealService) {
        this.dealService = dealService;
    }

    @GetMapping
    public PageResponse<DealView> list(@AuthenticationPrincipal CurrentUser user,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(required = false) UUID stageId,
                                       @RequestParam(required = false) UUID companyId,
                                       @RequestParam(required = false) StageKind status,
                                       @RequestParam(required = false) UUID ownerId,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "25") int size,
                                       @RequestParam(required = false) String sort,
                                       @RequestParam(required = false) String dir) {
        return dealService.list(user.organizationId(), q, stageId, companyId, status, ownerId,
                page, size, sort, dir);
    }

    @GetMapping("/board")
    public List<BoardColumn> board(@AuthenticationPrincipal CurrentUser user) {
        return dealService.board(user.organizationId());
    }

    @GetMapping("/{id}")
    public DealView get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return dealService.get(user.organizationId(), id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public DealView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody DealRequest request) {
        return dealService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public DealView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                           @Valid @RequestBody DealRequest request) {
        return dealService.update(user, id, request);
    }

    @PatchMapping("/{id}/stage")
    @PreAuthorize("hasRole('MEMBER')")
    public DealView move(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                         @Valid @RequestBody MoveDealRequest request) {
        return dealService.moveToStage(user, id, request.stageId());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        dealService.delete(user, id);
    }
}
