-- White Cat OS: admin-issued, single-use password reset links (no email delivery exists yet).
-- Only the SHA-256 of the token is stored. At most one open link per user: issuing a new one closes the old.
create table password_resets (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid         not null references users (id) on delete cascade,
    organization_id uuid         not null references organizations (id) on delete cascade,
    token_hash      varchar(64)  not null,
    created_by      uuid         references users (id) on delete set null,
    created_at      timestamptz  not null default now(),
    expires_at      timestamptz  not null,
    closed_at       timestamptz,
    constraint password_resets_expiry_after_creation check (expires_at > created_at)
);
create unique index ux_password_resets_token_hash on password_resets (token_hash);
create unique index ux_password_resets_one_open_per_user on password_resets (user_id) where closed_at is null;
