package com.whitecat.os.billing;

import com.whitecat.os.organization.InvitationRepository;
import com.whitecat.os.organization.MembershipRepository;
import com.whitecat.os.organization.OrganizationCreated;
import com.whitecat.os.organization.SeatLimitProvider;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Subscription state per organization. Payment-provider integration (checkout, webhooks, plan
 * changes) is intentionally NOT implemented yet: a plan change endpoint without payment would be a
 * free-upgrade hole. Every organization starts on FREE.
 */
@Service
public class SubscriptionService implements SeatLimitProvider {

    private final SubscriptionRepository subscriptions;
    private final MembershipRepository memberships;
    private final InvitationRepository invitations;

    public SubscriptionService(SubscriptionRepository subscriptions, MembershipRepository memberships,
                               InvitationRepository invitations) {
        this.subscriptions = subscriptions;
        this.memberships = memberships;
        this.invitations = invitations;
    }

    /** Runs synchronously inside the organization-creation transaction. */
    @EventListener
    public void onOrganizationCreated(OrganizationCreated event) {
        subscriptions.save(new Subscription(event.organizationId(), Plan.FREE, SubscriptionStatus.ACTIVE));
    }

    @Override
    @Transactional(readOnly = true)
    public int seatLimit(UUID organizationId) {
        return subscriptions.findByOrganizationId(organizationId)
                .map(s -> s.getPlan().getSeats())
                .orElse(Plan.FREE.getSeats());
    }

    @Transactional(readOnly = true)
    public SubscriptionView view(UUID organizationId) {
        Subscription subscription = subscriptions.findByOrganizationId(organizationId).orElse(null);
        Plan plan = subscription == null ? Plan.FREE : subscription.getPlan();
        SubscriptionStatus status = subscription == null ? SubscriptionStatus.ACTIVE : subscription.getStatus();
        long members = memberships.countByOrganizationId(organizationId);
        long pending = invitations.countPending(organizationId, Instant.now());
        return new SubscriptionView(plan, plan.getLabel(), status, plan.getSeats(), members, pending,
                subscription == null ? null : subscription.getCurrentPeriodEnd());
    }

    public record SubscriptionView(Plan plan, String planLabel, SubscriptionStatus status, int seatLimit,
                                   long members, long pendingInvitations, Instant currentPeriodEnd) {
    }
}
