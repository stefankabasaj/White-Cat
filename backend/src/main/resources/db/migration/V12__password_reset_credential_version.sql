-- Legacy reset links have no recorded credential version, so close them during upgrade.
alter table password_resets add column credential_version uuid;
update password_resets r
set credential_version = u.credential_version,
    closed_at = coalesce(r.closed_at, now())
from users u
where u.id = r.user_id;
alter table password_resets alter column credential_version set not null;
