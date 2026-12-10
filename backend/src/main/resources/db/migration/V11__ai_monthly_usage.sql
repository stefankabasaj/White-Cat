-- Preserve recorded usage, then count admissions before contacting the provider.
create table ai_monthly_usage (
    organization_id uuid not null references organizations (id) on delete cascade,
    month_start date not null,
    requests bigint not null,
    primary key (organization_id, month_start),
    constraint ai_monthly_usage_non_negative check (requests >= 0),
    constraint ai_monthly_usage_month_start check (extract(day from month_start) = 1)
);

insert into ai_monthly_usage (organization_id, month_start, requests)
select organization_id, date_trunc('month', created_at at time zone 'UTC')::date, count(*)
from ai_requests
group by organization_id, date_trunc('month', created_at at time zone 'UTC')::date;
