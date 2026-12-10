-- Verbatim copies of the statements in AiContextService (replace :org with a UUID literal to run).

-- projects_sql
            select id, name, status from projects
            where organization_id = :org and status in ('ACTIVE', 'PLANNED', 'ON_HOLD')
            order by updated_at desc, id limit 20;

-- overdue_invoices_sql
            select i.number, c.name as client, i.due_date,
                   (select coalesce(sum(round(it.quantity * it.unit_price, 2)), 0) from invoice_items it
                     where it.organization_id = i.organization_id and it.invoice_id = i.id) as total
            from invoices i
            left join companies c on c.organization_id = i.organization_id and c.id = i.company_id
            where i.organization_id = :org and i.status = 'SENT' and i.due_date < current_date
            order by i.due_date, i.id limit 10;

-- overdue_tasks_sql
            select t.title, p.name as project, t.due_date
            from tasks t
            join projects p on p.organization_id = t.organization_id and p.id = t.project_id
            where t.organization_id = :org and t.status <> 'DONE' and t.due_date < current_date
            order by t.due_date, t.id limit 10;

-- deals_sql
            select count(d.id) as deals, coalesce(sum(d.amount), 0) as value
            from deals d
            join pipeline_stages s on s.organization_id = d.organization_id and s.id = d.stage_id
            where d.organization_id = :org and s.kind = 'OPEN';
