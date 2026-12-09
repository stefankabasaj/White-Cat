package com.whitecat.os.automation;

import com.whitecat.os.automation.AutomationDtos.RuleRequest;
import com.whitecat.os.automation.AutomationDtos.RuleView;
import com.whitecat.os.automation.AutomationDtos.RunResult;
import com.whitecat.os.automation.AutomationDtos.RunView;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Read: any member. Create/edit/delete/run: ADMIN+, because automations create work on the team's behalf. */
@RestController
@RequestMapping("/api/automations")
public class AutomationController {

    private final AutomationService service;
    private final AutomationEngine engine;

    public AutomationController(AutomationService service, AutomationEngine engine) {
        this.service = service;
        this.engine = engine;
    }

    @GetMapping
    public List<RuleView> list(@AuthenticationPrincipal CurrentUser user) {
        return service.list(user.organizationId());
    }

    @GetMapping("/runs")
    public PageResponse<RunView> runs(@AuthenticationPrincipal CurrentUser user,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "25") int size) {
        return service.runs(user.organizationId(), page, size);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public RuleView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody RuleRequest request) {
        return service.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public RuleView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                           @Valid @RequestBody RuleRequest request) {
        return service.update(user, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        service.delete(user, id);
    }

    /** Evaluates this organization's rules now; safe to call repeatedly because each invoice is claimed once. */
    @PostMapping("/run")
    @PreAuthorize("hasRole('ADMIN')")
    public RunResult run(@AuthenticationPrincipal CurrentUser user) {
        return engine.run(user.organizationId());
    }
}
