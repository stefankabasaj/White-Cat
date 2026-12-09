package com.whitecat.os.finance;

import com.whitecat.os.finance.FinanceDtos.FinanceSummary;
import com.whitecat.os.finance.FinanceDtos.MonthlyFinance;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plain SQL, every statement scoped by :org. Invoice totals are the sum of per-line amounts rounded to cents,
 * exactly as {@link InvoiceService} computes them. The statements are kept verbatim in
 * src/test/sql/finance_queries.sql, where they were executed on PostgreSQL 16 with a second tenant present.
 * "This month" follows the database server's clock and time zone.
 */
@Service
public class FinanceSummaryService {

    private static final String TOTALS_CTE = """
            with totals as (
              select i.id, i.status, i.due_date, i.paid_at,
                     coalesce(sum(round(it.quantity * it.unit_price, 2)), 0) as total
              from invoices i
              left join invoice_items it on it.organization_id = i.organization_id and it.invoice_id = i.id
              where i.organization_id = :org
              group by i.id, i.status, i.due_date, i.paid_at
            )
            """;

    static final String INVOICE_SQL = TOTALS_CTE + """
            select
              coalesce(sum(total) filter (where status = 'SENT'), 0) as outstanding,
              count(*) filter (where status = 'SENT') as outstanding_count,
              coalesce(sum(total) filter (where status = 'SENT' and due_date < current_date), 0) as overdue,
              count(*) filter (where status = 'SENT' and due_date < current_date) as overdue_count,
              coalesce(sum(total) filter (where status = 'PAID' and paid_at >= date_trunc('month', now())), 0) as received_month,
              coalesce(sum(total) filter (where status = 'DRAFT'), 0) as draft_total
            from totals
            """;

    static final String SPENT_SQL = """
            select coalesce(sum(amount), 0)
            from expenses
            where organization_id = :org and expense_date >= date_trunc('month', now())::date
            """;

    static final String MONTHS_SQL = TOTALS_CTE + """
            select to_char(m.ms, 'YYYY-MM') as month,
                   coalesce((select sum(t.total) from totals t
                              where t.status = 'PAID' and t.paid_at >= m.ms and t.paid_at < m.ms + interval '1 month'), 0) as received,
                   coalesce((select sum(e.amount) from expenses e
                              where e.organization_id = :org and e.expense_date >= m.ms::date
                                and e.expense_date < (m.ms + interval '1 month')::date), 0) as spent
            from generate_series(date_trunc('month', now()) - interval '5 months', date_trunc('month', now()),
                                 interval '1 month') as m(ms)
            order by m.ms
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FinanceSummaryService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public FinanceSummary summary(UUID organizationId, String currency) {
        MapSqlParameterSource params = new MapSqlParameterSource("org", organizationId);
        BigDecimal spent = jdbc.queryForObject(SPENT_SQL, params, BigDecimal.class);
        List<MonthlyFinance> months = jdbc.query(MONTHS_SQL, params, (rs, i) -> new MonthlyFinance(
                rs.getString("month"), rs.getBigDecimal("received"), rs.getBigDecimal("spent")));
        return jdbc.queryForObject(INVOICE_SQL, params, (rs, i) -> new FinanceSummary(currency,
                rs.getBigDecimal("outstanding"), rs.getLong("outstanding_count"), rs.getBigDecimal("overdue"),
                rs.getLong("overdue_count"), rs.getBigDecimal("received_month"), spent,
                rs.getBigDecimal("received_month").subtract(spent), rs.getBigDecimal("draft_total"), months));
    }
}
