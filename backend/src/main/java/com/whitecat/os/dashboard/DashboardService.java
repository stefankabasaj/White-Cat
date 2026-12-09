package com.whitecat.os.dashboard;

import com.whitecat.os.dashboard.DashboardSummary.ActivityItem;
import com.whitecat.os.dashboard.DashboardSummary.Counts;
import com.whitecat.os.dashboard.DashboardSummary.Kpis;
import com.whitecat.os.dashboard.DashboardSummary.MonthlyRevenue;
import com.whitecat.os.dashboard.DashboardSummary.Signal;
import com.whitecat.os.dashboard.DashboardSummary.StageBucket;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aggregations are plain SQL (clearer and faster than entity graphs for reporting). EVERY query is
 * scoped by :org, and the same statements are kept in src/test/sql/dashboard_queries.sql, where they
 * were executed against PostgreSQL 16 with a second tenant's data present to prove isolation.
 */
@Service
public class DashboardService {

    private static final String KPI_SQL = """
            select
              coalesce(sum(d.amount) filter (where s.kind = 'OPEN'), 0) as open_value,
              count(*) filter (where s.kind = 'OPEN') as open_deals,
              coalesce(sum(d.amount) filter (where s.kind = 'WON' and d.closed_at >= date_trunc('month', now())), 0) as won_this_month,
              coalesce(sum(d.amount) filter (where s.kind = 'WON' and d.closed_at >= date_trunc('month', now()) - interval '1 month'
                                               and d.closed_at < date_trunc('month', now())), 0) as won_last_month,
              count(*) filter (where s.kind = 'WON' and d.closed_at >= now() - interval '90 days') as won_90,
              count(*) filter (where s.kind = 'LOST' and d.closed_at >= now() - interval '90 days') as lost_90,
              avg(d.amount) filter (where s.kind = 'WON' and d.closed_at >= now() - interval '90 days') as avg_won_90
            from deals d
            join pipeline_stages s on s.organization_id = d.organization_id and s.id = d.stage_id
            where d.organization_id = :org
            """;

    private static final String COUNTS_SQL = """
            select
              (select count(*) from companies where organization_id = :org and type = 'CLIENT') as clients,
              (select count(*) from companies where organization_id = :org and type = 'PROSPECT') as prospects,
              (select count(*) from contacts where organization_id = :org) as contacts,
              (select count(*) from memberships where organization_id = :org) as members,
              (select count(*) from invitations where organization_id = :org and accepted_at is null
                  and revoked_at is null and expires_at > now()) as pending_invitations,
              (select count(*) from companies where organization_id = :org) as companies,
              (select count(*) from deals where organization_id = :org) as deals,
              (select count(*) from projects where organization_id = :org) as projects,
              (select count(*) from projects where organization_id = :org and status = 'ACTIVE') as active_projects,
              (select count(*) from tasks where organization_id = :org and status <> 'DONE') as open_tasks,
              (select count(*) from invoices where organization_id = :org) as invoices
            """;

    private static final String PIPELINE_SQL = """
            select s.id, s.name, s.kind, count(d.id) as deals, coalesce(sum(d.amount), 0) as amount
            from pipeline_stages s
            left join deals d on d.organization_id = s.organization_id and d.stage_id = s.id
            where s.organization_id = :org
            group by s.id, s.name, s.kind, s.position
            order by s.position
            """;

    private static final String REVENUE_SQL = """
            select to_char(m.month_start, 'YYYY-MM') as month, coalesce(sum(d.amount), 0) as won
            from generate_series(date_trunc('month', now()) - interval '5 months', date_trunc('month', now()), interval '1 month') as m(month_start)
            left join deals d
              on d.organization_id = :org
             and d.closed_at >= m.month_start
             and d.closed_at <  m.month_start + interval '1 month'
             and exists (select 1 from pipeline_stages s
                         where s.organization_id = d.organization_id and s.id = d.stage_id and s.kind = 'WON')
            group by m.month_start
            order by m.month_start
            """;

    private static final String SIGNALS_SQL = """
            select
              count(*) filter (where s.kind = 'OPEN' and d.expected_close_date < current_date) as overdue,
              count(*) filter (where s.kind = 'OPEN' and d.expected_close_date between current_date and current_date + 7) as closing_soon,
              count(*) filter (where s.kind = 'OPEN' and d.updated_at < now() - interval '14 days') as stalled
            from deals d
            join pipeline_stages s on s.organization_id = d.organization_id and s.id = d.stage_id
            where d.organization_id = :org
            """;

    private static final String TASK_SIGNALS_SQL = """
            select
              count(*) filter (where status <> 'DONE' and due_date < current_date) as overdue_tasks,
              count(*) filter (where status <> 'DONE' and due_date between current_date and current_date + 3) as due_soon_tasks
            from tasks
            where organization_id = :org
            """;

    private static final String INVOICE_SIGNALS_SQL = """
            select count(*) as overdue_invoices
            from invoices
            where organization_id = :org and status = 'SENT' and due_date < current_date
            """;

    private static final String ACTIVITY_SQL = """
            select a.action, a.summary, u.full_name, a.created_at
            from audit_log a left join users u on u.id = a.actor_id
            where a.organization_id = :org
            order by a.created_at desc
            limit 8
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public DashboardService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardSummary summary(UUID organizationId, String currency) {
        MapSqlParameterSource params = new MapSqlParameterSource("org", organizationId);

        Kpis kpis = jdbc.queryForObject(KPI_SQL, params, (rs, i) -> {
            long won90 = rs.getLong("won_90");
            long lost90 = rs.getLong("lost_90");
            Double winRate = (won90 + lost90) == 0 ? null : (double) won90 / (won90 + lost90);
            BigDecimal avg = rs.getBigDecimal("avg_won_90");
            return new Kpis(rs.getBigDecimal("open_value"), rs.getLong("open_deals"),
                    rs.getBigDecimal("won_this_month"), rs.getBigDecimal("won_last_month"), winRate,
                    avg == null ? null : avg.setScale(2, RoundingMode.HALF_UP));
        });

        long[] totals = new long[4]; // companies, deals, projects, invoices
        Counts counts = jdbc.queryForObject(COUNTS_SQL, params, (rs, i) -> {
            totals[0] = rs.getLong("companies");
            totals[1] = rs.getLong("deals");
            totals[2] = rs.getLong("projects");
            totals[3] = rs.getLong("invoices");
            return new Counts(rs.getLong("clients"), rs.getLong("prospects"), rs.getLong("contacts"),
                    rs.getLong("members"), rs.getLong("pending_invitations"),
                    rs.getLong("active_projects"), rs.getLong("open_tasks"));
        });

        List<StageBucket> pipeline = jdbc.query(PIPELINE_SQL, params, (rs, i) -> new StageBucket(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("kind"),
                rs.getLong("deals"), rs.getBigDecimal("amount")));

        List<MonthlyRevenue> revenue = jdbc.query(REVENUE_SQL, params,
                (rs, i) -> new MonthlyRevenue(rs.getString("month"), rs.getBigDecimal("won")));

        List<Signal> signals = jdbc.queryForObject(SIGNALS_SQL, params, (rs, i) -> signals(
                rs.getLong("overdue"), rs.getLong("closing_soon"), rs.getLong("stalled")));

        long[] taskSignals = jdbc.queryForObject(TASK_SIGNALS_SQL, params,
                (rs, i) -> new long[] {rs.getLong("overdue_tasks"), rs.getLong("due_soon_tasks")});
        signals = new ArrayList<>(signals);
        addTaskSignals(signals, taskSignals[0], taskSignals[1]);
        Long overdueInvoices = jdbc.queryForObject(INVOICE_SIGNALS_SQL, params, Long.class);
        if (overdueInvoices != null && overdueInvoices > 0) {
            signals.add(new Signal("overdue-invoices", "warning",
                    overdueInvoices + (overdueInvoices == 1 ? " invoice is" : " invoices are") + " past due",
                    "Follow up on unpaid invoices.", overdueInvoices));
        }

        List<ActivityItem> activity = jdbc.query(ACTIVITY_SQL, params, (rs, i) -> new ActivityItem(
                rs.getString("action"), rs.getString("summary"), rs.getString("full_name"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant()));

        boolean empty = totals[0] == 0 && totals[1] == 0 && totals[2] == 0 && totals[3] == 0 && counts.contacts() == 0;
        return new DashboardSummary(currency, empty, kpis, counts, pipeline, revenue, signals, activity);
    }

    private static void addTaskSignals(List<Signal> signals, long overdue, long dueSoon) {
        if (overdue > 0) {
            signals.add(new Signal("overdue-tasks", "warning",
                    overdue + (overdue == 1 ? " task is" : " tasks are") + " past due",
                    "Reschedule or finish overdue project work.", overdue));
        }
        if (dueSoon > 0) {
            signals.add(new Signal("tasks-due-soon", "info",
                    dueSoon + (dueSoon == 1 ? " task is" : " tasks are") + " due within 3 days",
                    "Check that owners have what they need.", dueSoon));
        }
    }

    private static List<Signal> signals(long overdue, long closingSoon, long stalled) {
        List<Signal> result = new ArrayList<>();
        if (overdue > 0) {
            result.add(new Signal("overdue-deals", "warning",
                    overdue + (overdue == 1 ? " open deal is" : " open deals are") + " past the expected close date",
                    "Update the close date or move the deal forward.", overdue));
        }
        if (stalled > 0) {
            result.add(new Signal("stalled-deals", "warning",
                    stalled + (stalled == 1 ? " open deal has" : " open deals have") + " had no updates in 14 days",
                    "Review deals that have not been updated recently.", stalled));
        }
        if (closingSoon > 0) {
            result.add(new Signal("closing-soon", "info",
                    closingSoon + (closingSoon == 1 ? " deal is" : " deals are") + " expected to close within 7 days",
                    "Make sure proposals and contracts are ready.", closingSoon));
        }
        return result;
    }
}
