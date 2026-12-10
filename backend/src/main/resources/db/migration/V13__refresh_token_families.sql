-- Historical rotation relationships were not recorded. Each legacy token starts its own family.
alter table refresh_tokens add column family_id uuid;
update refresh_tokens set family_id = id;
alter table refresh_tokens alter column family_id set not null;
create index ix_refresh_tokens_user_family_active
    on refresh_tokens (user_id, family_id) where revoked_at is null;
