-- Bind tokens to the user's current credential version.
alter table users add column credential_version uuid not null default gen_random_uuid();
alter table refresh_tokens add column credential_version uuid;
update refresh_tokens t set credential_version = u.credential_version from users u where u.id = t.user_id;
alter table refresh_tokens alter column credential_version set not null;
