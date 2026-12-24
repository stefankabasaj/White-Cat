-- One bounded admission window per organization, shared by every replica.
create table ai_admission_rate (
    organization_id uuid primary key references organizations (id) on delete cascade,
    window_start timestamptz not null,
    requests integer not null check (requests > 0)
);
