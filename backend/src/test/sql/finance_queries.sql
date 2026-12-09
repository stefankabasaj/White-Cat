-- Verbatim copies of the statements in FinanceSummaryService (replace :org with a UUID literal to run).

-- invoice summary
            with totals as (
              select i.id, i.status, i.due_date, i.paid_at,
                     coalesce(sum(round(it.quantity * it.unit_price, 2)), 0) as total
              from invoices i
              left join invoice_items it on it.organization_id = i.organization_id and it.invoice_id = i.id
              where i.organization_id = :org
              group by i.id, i.status, i.due_date, i.paid_at
            )
                        select
              coalesce(sum(total) filter (where status = 'SENT'), 0) as outstanding,
              count(*) filter (where status = 'SENT') as outstanding_count,
              coalesce(sum(total) filter (where status = 'SENT' and due_date < current_date), 0) as overdue,
              count(*) filter (where status = 'SENT' and due_date < current_date) as overdue_count,
              coalesce(sum(total) filter (where status = 'PAID' and paid_at >= date_trunc('month', now())), 0) as received_month,
              coalesce(sum(total) filter (where status = 'DRAFT'), 0) as draft_total
            from totals;

-- spent this month
            select coalesce(sum(amount), 0)
            from expenses
            where organization_id = :org and expense_date >= date_trunc('month', now())::date
              and expense_date < (date_trunc('month', now()) + interval '1 month')::date;

-- six months
            with totals as (
              select i.id, i.status, i.due_date, i.paid_at,
                     coalesce(sum(round(it.quantity * it.unit_price, 2)), 0) as total
              from invoices i
              left join invoice_items it on it.organization_id = i.organization_id and it.invoice_id = i.id
              where i.organization_id = :org
              group by i.id, i.status, i.due_date, i.paid_at
            )
                        select to_char(m.ms, 'YYYY-MM') as month,
                   coalesce((select sum(t.total) from totals t
                              where t.status = 'PAID' and t.paid_at >= m.ms and t.paid_at < m.ms + interval '1 month'), 0) as received,
                   coalesce((select sum(e.amount) from expenses e
                              where e.organization_id = :org and e.expense_date >= m.ms::date
                                and e.expense_date < (m.ms + interval '1 month')::date), 0) as spent
            from generate_series(date_trunc('month', now()) - interval '5 months', date_trunc('month', now()),
                                 interval '1 month') as m(ms)
            order by m.ms;
