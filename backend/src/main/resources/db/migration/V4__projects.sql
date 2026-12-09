-- White Cat OS: project management (projects and tasks).
-- Same tenancy rules as the CRM: organization_id everywhere, composite foreign keys so the database
-- itself refuses a task that points at another organization's project, or a project at another's company.

create table projects (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    name            varchar(160)  not null,
    description     text,
    status          varchar(12)   not null default 'PLANNED',
    company_id      uuid,
    owner_id        uuid          references users (id) on delete set null,
    start_date      date,
    due_date        date,
    budget          numeric(14,2),
    demo            boolean       not null default false,
    created_by      uuid          references users (id) on delete set null,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    constraint projects_status_valid check (status in ('PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED')),
    constraint projects_budget_non_negative check (budget is null or budget >= 0),
    constraint projects_dates_ordered check (start_date is null or due_date is null or due_date >= start_date),
    constraint uq_projects_org_id unique (organization_id, id),
    constraint fk_projects_company foreign key (organization_id, company_id)
        references companies (organization_id, id) on delete set null (company_id)
);
create index ix_projects_org_status on projects (organization_id, status);
create index ix_projects_org_name on projects (organization_id, lower(name));
create index ix_projects_org_company on projects (organization_id, company_id);

create table tasks (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    project_id      uuid          not null,
    title           varchar(200)  not null,
    description     text,
    status          varchar(12)   not null default 'TODO',
    priority        varchar(8)    not null default 'MEDIUM',
    assignee_id     uuid          references users (id) on delete set null,
    due_date        date,
    completed_at    timestamptz,
    demo            boolean       not null default false,
    created_by      uuid          references users (id) on delete set null,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    constraint tasks_status_valid check (status in ('TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE')),
    constraint tasks_priority_valid check (priority in ('LOW', 'MEDIUM', 'HIGH')),
    constraint tasks_completed_matches_status check ((status = 'DONE') = (completed_at is not null)),
    constraint uq_tasks_org_id unique (organization_id, id),
    constraint fk_tasks_project foreign key (organization_id, project_id)
        references projects (organization_id, id) on delete cascade
);
create index ix_tasks_org_project on tasks (organization_id, project_id);
create index ix_tasks_org_assignee on tasks (organization_id, assignee_id);
create index ix_tasks_org_due on tasks (organization_id, due_date) where status <> 'DONE';
