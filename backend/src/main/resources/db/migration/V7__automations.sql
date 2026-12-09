-- White Cat OS: automations (rules that react to business data).
-- v1 has one trigger (an invoice is overdue) and one action (create a follow-up task). A rule fires AT MOST ONCE
-- per subject: the unique (rule_id, subject_id) row is the claim, so the hourly scheduler, a manual "run now" and
-- several app instances can never create the same task twice.

create table automation_rules (
    id                uuid primary key default gen_random_uuid(),
    organization_id   uuid          not null references organizations (id) on delete cascade,
    name              varchar(120)  not null,
    enabled           boolean       not null default true,
    trigger           varchar(20)   not null default 'INVOICE_OVERDUE',
    min_days_overdue  integer       not null default 0,
    project_id        uuid,
    task_title        varchar(200)  not null,
    task_priority     varchar(8)    not null default 'MEDIUM',
    created_by        uuid          references users (id) on delete set null,
    created_at        timestamptz   not null default now(),
    updated_at        timestamptz   not null default now(),
    constraint automation_rules_trigger_valid check (trigger in ('INVOICE_OVERDUE')),
    constraint automation_rules_days_range check (min_days_overdue between 0 and 365),
    constraint automation_rules_priority_valid check (task_priority in ('LOW', 'MEDIUM', 'HIGH')),
    constraint uq_automation_rules_org_id unique (organization_id, id),
    constraint fk_automation_rules_project foreign key (organization_id, project_id)
        references projects (organization_id, id) on delete set null (project_id)
);
create index ix_automation_rules_org on automation_rules (organization_id, enabled);

create table automation_runs (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    rule_id         uuid          not null,
    subject_id      uuid          not null,
    subject_label   varchar(120)  not null,
    task_id         uuid,
    created_at      timestamptz   not null default now(),
    constraint uq_automation_runs_rule_subject unique (rule_id, subject_id),
    constraint fk_automation_runs_rule foreign key (organization_id, rule_id)
        references automation_rules (organization_id, id) on delete cascade,
    constraint fk_automation_runs_task foreign key (organization_id, task_id)
        references tasks (organization_id, id) on delete set null (task_id)
);
create index ix_automation_runs_org_created on automation_runs (organization_id, created_at desc);
