package com.whitecat.os.dashboard;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.organization.OrganizationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final OrganizationService organizationService;

    public DashboardController(DashboardService dashboardService, OrganizationService organizationService) {
        this.dashboardService = dashboardService;
        this.organizationService = organizationService;
    }

    @GetMapping("/summary")
    public DashboardSummary summary(@AuthenticationPrincipal CurrentUser user) {
        String currency = organizationService.get(user.organizationId()).getCurrency();
        return dashboardService.summary(user.organizationId(), currency);
    }
}
