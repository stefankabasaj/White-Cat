package com.whitecat.os.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds the model's business context from tenant-filtered queries, capped lists and trimmed fields. */
@Service
public class AiContextService {

    private static final String PROJECTS_SQL = """
            select id, name, status from projects
            where organization_id = :org and status in ('ACTIVE', 'PLANNED', 'ON_HOLD')
            order by updated_at desc, id limit 20
            """;

    private static final String OVERDUE_INVOICES_SQL = """
            select i.number, c.name as client, i.due_date,
                   (select coalesce(sum(round(it.quantity * it.unit_price, 2)), 0) from invoice_items it
                     where it.organization_id = i.organization_id and it.invoice_id = i.id) as total
            from invoices i
            left join companies c on c.organization_id = i.organization_id and c.id = i.company_id
            where i.organization_id = :org and i.status = 'SENT' and i.due_date < current_date
            order by i.due_date, i.id limit 10
            """;

    private static final String OVERDUE_TASKS_SQL = """
            select t.title, p.name as project, t.due_date
            from tasks t
            join projects p on p.organization_id = t.organization_id and p.id = t.project_id
            where t.organization_id = :org and t.status <> 'DONE' and t.due_date < current_date
            order by t.due_date, t.id limit 10
            """;

    private static final String DEALS_SQL = """
            select count(d.id) as deals, coalesce(sum(d.amount), 0) as value
            from deals d
            join pipeline_stages s on s.organization_id = d.organization_id and s.id = d.stage_id
            where d.organization_id = :org and s.kind = 'OPEN'
            """;

    private record OpenDeals(long count, BigDecimal total) {}

    private final NamedParameterJdbcTemplate jdbc;

    public AiContextService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public String build(UUID organizationId, String currency) {
        MapSqlParameterSource params = new MapSqlParameterSource("org", organizationId);
        List<String> projects = jdbc.query(PROJECTS_SQL, params, (rs, i) ->
                rs.getObject("id", UUID.class) + " | " + AiContextFormatter.clean(rs.getString("name"), 80)
                        + " | " + rs.getString("status"));
        List<String> invoices = jdbc.query(OVERDUE_INVOICES_SQL, params, (rs, i) ->
                AiContextFormatter.clean(rs.getString("number"), 32) + " | "
                        + AiContextFormatter.clean(rs.getString("client"), 80) + " | due "
                        + rs.getObject("due_date", LocalDate.class) + " | "
                        + rs.getBigDecimal("total").setScale(2, RoundingMode.HALF_UP));
        List<String> tasks = jdbc.query(OVERDUE_TASKS_SQL, params, (rs, i) ->
                AiContextFormatter.clean(rs.getString("title"), 100) + " | "
                        + AiContextFormatter.clean(rs.getString("project"), 80) + " | "
                        + rs.getObject("due_date", LocalDate.class));
        OpenDeals deals = jdbc.queryForObject(DEALS_SQL, params, (rs, row) ->
                new OpenDeals(rs.getLong("deals"), rs.getBigDecimal("value")));
        if (deals == null) {
            throw new IllegalStateException("Open deal aggregate returned no row");
        }
        return AiContextFormatter.render(LocalDate.now(), currency, projects, invoices, tasks, deals.count(),
                deals.total().setScale(2, RoundingMode.HALF_UP).toPlainString());
    }
}
