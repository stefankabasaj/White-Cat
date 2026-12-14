-- Dashboard queries used by DashboardService. Run with psql -v org="'<uuid>'" -f dashboard_queries.sql

-- KPI
select
  coalesce(sum(d.amount) filter (where s.kind = 'OPEN'), 0) as open_value,
  count(*) filter (where s.kind = 'OPEN') as open_deals,
  coalesce(sum(d.amount) filter (where s.kind = 'WON' and d.closed_at >= date_trunc('month', now())), 0) as won_this_month,
  coalesce(sum(d.amount) filter (where s.kind = 'WON' and d.closed_at >= date_trunc('month', now()) - interval '1 month'
                                   and d.closed_at < date_trunc('month', now())), 0) as won_last_month,
  count(*) filter (where s.kind = 'WON' and d.closed_at >= now() - interval '90 days') as won_90,
  count(*) filter (where s.kind = 'LOST' and d.closed_at >= now() - interval '90 days') as lost_90,
  avg(d.amount) filter (where s.kind = 'WON' and d.closed_at >= now() - interval '90 days') as avg_won_90,
  count(*) as deals,
  count(*) filter (where s.kind = 'OPEN' and d.expected_close_date < current_date) as overdue,
  count(*) filter (where s.kind = 'OPEN' and d.expected_close_date between current_date and current_date + 7) as closing_soon,
  count(*) filter (where s.kind = 'OPEN' and d.updated_at < now() - interval '14 days') as stalled
from deals d
join pipeline_stages s on s.organization_id = d.organization_id and s.id = d.stage_id
where d.organization_id = :org;

-- COUNTS
select c.*, p.*, t.*, i.*,
  (select count(*) from contacts where organization_id = :org) as contacts,
  (select count(*) from memberships where organization_id = :org) as members,
  (select count(*) from invitations where organization_id = :org and accepted_at is null
      and revoked_at is null and expires_at > now()) as pending_invitations
from (select count(*) as companies,
             count(*) filter (where type = 'CLIENT') as clients,
             count(*) filter (where type = 'PROSPECT') as prospects
      from companies where organization_id = :org) c
cross join (select count(*) as projects, count(*) filter (where status = 'ACTIVE') as active_projects
            from projects where organization_id = :org) p
cross join (select count(*) filter (where status <> 'DONE') as open_tasks,
                   count(*) filter (where status <> 'DONE' and due_date < current_date) as overdue_tasks,
                   count(*) filter (where status <> 'DONE' and due_date between current_date and current_date + 3) as due_soon_tasks
            from tasks where organization_id = :org) t
cross join (select count(*) as invoices,
                   count(*) filter (where status = 'SENT' and due_date < current_date) as overdue_invoices
            from invoices where organization_id = :org) i;

-- PIPELINE
select s.id, s.name, s.kind, count(d.id) as deals, coalesce(sum(d.amount), 0) as amount
from pipeline_stages s
left join deals d on d.organization_id = s.organization_id and d.stage_id = s.id
where s.organization_id = :org
group by s.id, s.name, s.kind, s.position
order by s.position;

-- REVENUE
select to_char(m.month_start, 'YYYY-MM') as month, coalesce(sum(d.amount), 0) as won
from generate_series(date_trunc('month', now()) - interval '5 months', date_trunc('month', now()), interval '1 month') as m(month_start)
left join deals d
  on d.organization_id = :org
 and d.closed_at >= m.month_start
 and d.closed_at <  m.month_start + interval '1 month'
 and exists (select 1 from pipeline_stages s
             where s.organization_id = d.organization_id and s.id = d.stage_id and s.kind = 'WON')
group by m.month_start
order by m.month_start;

-- ACTIVITY
select a.action, a.summary, u.full_name, a.created_at
from audit_log a left join users u on u.id = a.actor_id
where a.organization_id = :org
order by a.created_at desc, a.id
limit 8;
