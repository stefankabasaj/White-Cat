-- White Cat OS: AI workspace.
-- An AI request stores what was asked, what the model answered and the token usage (for metering).
-- The model can only PROPOSE actions. Each proposal is a row that does nothing until a person approves it;
-- approval runs the normal service with that person's permissions. Status changes are one-way.

create table ai_requests (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    user_id         uuid          references users (id) on delete set null,
    prompt          varchar(4000) not null,
    reply           text,
    status          varchar(10)   not null,
    error           varchar(300),
    model           varchar(80),
    input_tokens    integer       not null default 0,
    output_tokens   integer       not null default 0,
    created_at      timestamptz   not null default now(),
    constraint ai_requests_status_valid check (status in ('COMPLETED', 'FAILED')),
    constraint ai_requests_tokens_non_negative check (input_tokens >= 0 and output_tokens >= 0),
    constraint uq_ai_requests_org_id unique (organization_id, id)
);
create index ix_ai_requests_org_created on ai_requests (organization_id, created_at desc);

create table ai_actions (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    request_id      uuid          not null,
    type            varchar(16)   not null,
    status          varchar(10)   not null default 'PENDING',
    -- CREATE_TASK proposal (the only action type so far)
    project_id      uuid,
    title           varchar(200)  not null,
    description     varchar(2000),
    priority        varchar(8)    not null default 'MEDIUM',
    due_date        date,
    reason          varchar(500),
    -- decision
    decided_by      uuid          references users (id) on delete set null,
    decided_at      timestamptz,
    result_task_id  uuid,
    error           varchar(300),
    created_at      timestamptz   not null default now(),
    constraint ai_actions_type_valid check (type in ('CREATE_TASK')),
    constraint ai_actions_status_valid check (status in ('PENDING', 'APPROVED', 'EXECUTED', 'REJECTED', 'FAILED')),
    constraint ai_actions_priority_valid check (priority in ('LOW', 'MEDIUM', 'HIGH')),
    constraint ai_actions_decided_matches_status check ((status = 'PENDING') = (decided_at is null)),
    constraint fk_ai_actions_request foreign key (organization_id, request_id)
        references ai_requests (organization_id, id) on delete cascade
);
create index ix_ai_actions_request on ai_actions (organization_id, request_id);
create index ix_ai_actions_pending on ai_actions (organization_id) where status = 'PENDING';
