-- White Cat OS: finance (invoices with line items, expenses).
-- Invoice totals are NOT stored: they are always computed from the line items, so they cannot drift.
-- Amounts are in the organization's currency (organizations.currency); there is no per-invoice currency yet.

create table invoices (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    number          varchar(32)   not null,
    company_id      uuid,
    project_id      uuid,
    status          varchar(8)    not null default 'DRAFT',
    issue_date      date          not null,
    due_date        date          not null,
    notes           text,
    paid_at         timestamptz,
    demo            boolean       not null default false,
    created_by      uuid          references users (id) on delete set null,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    constraint invoices_status_valid check (status in ('DRAFT', 'SENT', 'PAID', 'VOID')),
    constraint invoices_dates_ordered check (due_date >= issue_date),
    constraint invoices_paid_matches_status check ((status = 'PAID') = (paid_at is not null)),
    constraint uq_invoices_org_id unique (organization_id, id),
    constraint uq_invoices_org_number unique (organization_id, number),
    constraint fk_invoices_company foreign key (organization_id, company_id)
        references companies (organization_id, id) on delete set null (company_id),
    constraint fk_invoices_project foreign key (organization_id, project_id)
        references projects (organization_id, id) on delete set null (project_id)
);
create index ix_invoices_org_status_due on invoices (organization_id, status, due_date);
create index ix_invoices_org_company on invoices (organization_id, company_id);

create table invoice_items (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    invoice_id      uuid          not null,
    position        integer       not null,
    description     varchar(300)  not null,
    quantity        numeric(12,2) not null,
    unit_price      numeric(14,2) not null,
    constraint invoice_items_quantity_positive check (quantity > 0),
    constraint invoice_items_price_non_negative check (unit_price >= 0),
    constraint uq_invoice_items_position unique (invoice_id, position),
    constraint fk_invoice_items_invoice foreign key (organization_id, invoice_id)
        references invoices (organization_id, id) on delete cascade
);
create index ix_invoice_items_invoice on invoice_items (organization_id, invoice_id);

create table expenses (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid          not null references organizations (id) on delete cascade,
    description     varchar(200)  not null,
    category        varchar(12)   not null default 'OTHER',
    vendor          varchar(160),
    amount          numeric(14,2) not null,
    expense_date    date          not null,
    project_id      uuid,
    demo            boolean       not null default false,
    created_by      uuid          references users (id) on delete set null,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    constraint expenses_category_valid check (category in
        ('SOFTWARE', 'HARDWARE', 'CONTRACTORS', 'MARKETING', 'TRAVEL', 'OFFICE', 'TAXES', 'OTHER')),
    constraint expenses_amount_positive check (amount > 0),
    constraint fk_expenses_project foreign key (organization_id, project_id)
        references projects (organization_id, id) on delete set null (project_id)
);
create index ix_expenses_org_date on expenses (organization_id, expense_date desc);
create index ix_expenses_org_category on expenses (organization_id, category);
