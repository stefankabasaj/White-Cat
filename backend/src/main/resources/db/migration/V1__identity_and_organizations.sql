-- White Cat OS: identity, organizations (tenants), memberships, invitations, refresh tokens.
-- Conventions:
--   * every tenant-owned table carries organization_id
--   * emails are stored lowercase (enforced by a CHECK) so plain equality is index-friendly
--   * only column types Hibernate's schema validation maps cleanly (no char(n), citext, jsonb)


create table users (
    id            uuid primary key default gen_random_uuid(),
    email         varchar(320) not null,
    password_hash varchar(100) not null,
    full_name     varchar(120) not null,
    enabled       boolean      not null default true,
    last_login_at timestamptz,
    created_at    timestamptz  not null default now(),
    updated_at    timestamptz  not null default now(),
    constraint users_email_lowercase check (email = lower(email))
);
create unique index ux_users_email on users (email);

create table organizations (
    id         uuid primary key default gen_random_uuid(),
    name       varchar(120) not null,
    slug       varchar(80)  not null,
    currency   varchar(3)   not null default 'USD',
    created_at timestamptz  not null default now(),
    updated_at timestamptz  not null default now(),
    constraint organizations_currency_format check (currency ~ '^[A-Z]{3}$')
);
create unique index ux_organizations_slug on organizations (slug);

create table memberships (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid        not null references organizations (id) on delete cascade,
    user_id         uuid        not null references users (id) on delete cascade,
    role            varchar(16) not null,
    created_at      timestamptz not null default now(),
    constraint memberships_role_valid check (role in ('OWNER', 'ADMIN', 'MEMBER', 'VIEWER')),
    constraint uq_memberships_org_user unique (organization_id, user_id)
);
create index ix_memberships_user on memberships (user_id);

create table invitations (
    id              uuid primary key default gen_random_uuid(),
    organization_id uuid         not null references organizations (id) on delete cascade,
    email           varchar(320) not null,
    role            varchar(16)  not null,
    token_hash      varchar(64)  not null,
    invited_by      uuid         not null references users (id) on delete cascade,
    created_at      timestamptz  not null default now(),
    expires_at      timestamptz  not null,
    accepted_at     timestamptz,
    revoked_at      timestamptz,
    constraint invitations_email_lowercase check (email = lower(email)),
    constraint invitations_role_valid check (role in ('ADMIN', 'MEMBER', 'VIEWER'))
);
create unique index ux_invitations_token_hash on invitations (token_hash);
-- at most one open invitation per (organization, email)
create unique index ux_invitations_open_email on invitations (organization_id, email)
    where accepted_at is null and revoked_at is null;

create table refresh_tokens (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid        not null references users (id) on delete cascade,
    organization_id uuid        not null references organizations (id) on delete cascade,
    token_hash      varchar(64) not null,
    created_at      timestamptz not null default now(),
    expires_at      timestamptz not null,
    revoked_at      timestamptz
);
create unique index ux_refresh_tokens_hash on refresh_tokens (token_hash);
create index ix_refresh_tokens_user on refresh_tokens (user_id);
