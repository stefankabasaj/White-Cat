package com.whitecat.os.billing;

import com.whitecat.os.billing.SubscriptionService.SubscriptionView;
import com.whitecat.os.common.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    private final SubscriptionService subscriptionService;

    public BillingController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping("/subscription")
    public SubscriptionView subscription(@AuthenticationPrincipal CurrentUser user) {
        return subscriptionService.view(user.organizationId());
    }
}
