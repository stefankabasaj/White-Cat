package com.whitecat.os.dashboard;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Everything the executive dashboard shows, computed from the organization's own data.
 * Nothing here is hard-coded: an organization with no data gets zeros and {@code empty = true}.
 */
public record DashboardSummary(
        String currency,
        boolean empty,
        Kpis kpis,
        Counts counts,
        List<StageBucket> pipeline,
        List<MonthlyRevenue> revenueByMonth,
        List<Signal> signals,
        List<ActivityItem> recentActivity) {

    /** winRate90d and averageWonDeal90d are null when there are no closed deals to compute them from. */
    public record Kpis(BigDecimal openPipelineValue, long openDeals, BigDecimal wonThisMonth,
                       BigDecimal wonLastMonth, Double winRate90d, BigDecimal averageWonDeal90d) {
    }

    public record Counts(long clients, long prospects, long contacts, long members, long pendingInvitations,
                         long activeProjects, long openTasks) {
    }

    public record StageBucket(UUID stageId, String name, String kind, long deals, BigDecimal amount) {
    }

    public record MonthlyRevenue(String month, BigDecimal won) {
    }

    /** Rule-based attention items (not AI). severity: warning | info */
    public record Signal(String id, String severity, String title, String detail, long count) {
    }

    public record ActivityItem(String action, String summary, String actorName, Instant at) {
    }
}
