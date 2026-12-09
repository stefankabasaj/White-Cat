-- Subscription architecture (provider-agnostic; Stripe ids are nullable placeholders for the
-- future payment integration) and a per-tenant audit trail.

create table subscriptions (
    id                       uuid primary key default gen_random_uuid(),
    organization_id          uuid        not null references organizations (id) on delete cascade,
    plan                     varchar(16) not null,
    status                   varchar(16) not null default 'ACTIVE',
    current_period_end       timestamptz,
    external_customer_id     varchar(100),
    external_subscription_id varchar(100),
    created_at               timestamptz not null default now(),
    updated_at               timestamptz not null default now(),
    constraint subscriptions_plan_valid check (plan in ('FREE', 'TEAM', 'BUSINESS')),
    constraint subscriptions_status_valid check (status in ('ACTIVE', 'TRIALING', 'PAST_DUE', 'CANCELED')),
    constraint uq_subscriptions_org unique (organization_id)
);

create table audit_log (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid         not null references organizations (id) on delete cascade,
    actor_id        uuid         references users (id) on delete set null,
    action          varchar(64)  not null,
    entity_type     varchar(48),
    entity_id       uuid,
    summary         varchar(300),
    created_at      timestamptz  not null default now()
);
create index ix_audit_log_org_created on audit_log (organization_id, created_at desc);
