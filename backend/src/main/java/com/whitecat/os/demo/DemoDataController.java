package com.whitecat.os.demo;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.demo.DemoDataService.DemoStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/demo-data")
@PreAuthorize("hasRole('ADMIN')")
public class DemoDataController {

    private final DemoDataService demoDataService;

    public DemoDataController(DemoDataService demoDataService) {
        this.demoDataService = demoDataService;
    }

    @GetMapping
    public DemoStatus status(@AuthenticationPrincipal CurrentUser user) {
        return demoDataService.status(user.organizationId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DemoStatus load(@AuthenticationPrincipal CurrentUser user) {
        return demoDataService.load(user);
    }

    @DeleteMapping
    public DemoStatus remove(@AuthenticationPrincipal CurrentUser user) {
        return demoDataService.remove(user);
    }
}
