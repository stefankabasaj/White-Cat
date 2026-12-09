package com.whitecat.os.finance;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.finance.FinanceDtos.FinanceSummary;
import com.whitecat.os.organization.OrganizationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/finance")
public class FinanceController {

    private final FinanceSummaryService summaryService;
    private final OrganizationService organizationService;

    public FinanceController(FinanceSummaryService summaryService, OrganizationService organizationService) {
        this.summaryService = summaryService;
        this.organizationService = organizationService;
    }

    @GetMapping("/summary")
    public FinanceSummary summary(@AuthenticationPrincipal CurrentUser user) {
        String currency = organizationService.get(user.organizationId()).getCurrency();
        return summaryService.summary(user.organizationId(), currency);
    }
}
