-- CRM: pipeline stages, companies, contacts, deals.
--
-- Tenant integrity is enforced by the database, not only by application code:
-- every cross-table reference is a COMPOSITE foreign key (organization_id, x_id), so a row can
-- never point at another tenant's company, contact or stage, even if application code has a bug.
-- "on delete set null (col)" (PostgreSQL 15+) nulls only the reference, never organization_id.

create table pipeline_stages (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid        not null references organizations (id) on delete cascade,
    name            varchar(60) not null,
    position        integer     not null,
    kind            varchar(8)  not null,
    probability     integer     not null default 0,
    created_at      timestamptz not null default now(),
    constraint pipeline_stages_kind_valid check (kind in ('OPEN', 'WON', 'LOST')),
    constraint pipeline_stages_probability_range check (probability between 0 and 100),
    constraint uq_pipeline_stages_org_id unique (organization_id, id),
    constraint uq_pipeline_stages_org_name unique (organization_id, name)
);

create table companies (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid         not null references organizations (id) on delete cascade,
    name            varchar(160) not null,
    type            varchar(16)  not null default 'PROSPECT',
    website         varchar(255),
    industry        varchar(80),
    email           varchar(320),
    phone           varchar(40),
    notes           text,
    demo            boolean      not null default false,
    created_by      uuid         references users (id) on delete set null,
    created_at      timestamptz  not null default now(),
    updated_at      timestamptz  not null default now(),
    constraint companies_type_valid check (type in ('PROSPECT', 'CLIENT', 'PARTNER', 'INACTIVE')),
    constraint uq_companies_org_id unique (organization_id, id)
);
create index ix_companies_org_name on companies (organization_id, lower(name));
create index ix_companies_org_type on companies (organization_id, type);

create table contacts (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid         not null references organizations (id) on delete cascade,
    company_id      uuid,
    first_name      varchar(80)  not null,
    last_name       varchar(80)  not null,
    email           varchar(320),
    phone           varchar(40),
    job_title       varchar(120),
    notes           text,
    demo            boolean      not null default false,
    created_by      uuid         references users (id) on delete set null,
    created_at      timestamptz  not null default now(),
    updated_at      timestamptz  not null default now(),
    constraint uq_contacts_org_id unique (organization_id, id),
    constraint fk_contacts_company foreign key (organization_id, company_id)
        references companies (organization_id, id) on delete set null (company_id)
);
create index ix_contacts_org_company on contacts (organization_id, company_id);
create index ix_contacts_org_last_name on contacts (organization_id, lower(last_name));

create table deals (
    id                  uuid primary key default gen_random_uuid(),
    organization_id     uuid          not null references organizations (id) on delete cascade,
    title               varchar(200)  not null,
    company_id          uuid,
    contact_id          uuid,
    stage_id            uuid          not null,
    amount              numeric(14,2) not null default 0,
    expected_close_date date,
    closed_at           timestamptz,
    owner_id            uuid          references users (id) on delete set null,
    notes               text,
    demo                boolean       not null default false,
    created_by          uuid          references users (id) on delete set null,
    created_at          timestamptz   not null default now(),
    updated_at          timestamptz   not null default now(),
    constraint deals_amount_non_negative check (amount >= 0),
    constraint uq_deals_org_id unique (organization_id, id),
    constraint fk_deals_company foreign key (organization_id, company_id)
        references companies (organization_id, id) on delete set null (company_id),
    constraint fk_deals_contact foreign key (organization_id, contact_id)
        references contacts (organization_id, id) on delete set null (contact_id),
    constraint fk_deals_stage foreign key (organization_id, stage_id)
        references pipeline_stages (organization_id, id)
);
create index ix_deals_org_stage on deals (organization_id, stage_id);
create index ix_deals_org_closed on deals (organization_id, closed_at);
create index ix_deals_org_expected_close on deals (organization_id, expected_close_date)
    where closed_at is null;
