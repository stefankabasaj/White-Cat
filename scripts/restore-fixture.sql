create table organizations (id integer primary key, name varchar(120) not null);
create table memberships (id integer primary key, organization_id integer not null references organizations(id), role varchar(16) not null check (role in ('OWNER','ADMIN','MEMBER','VIEWER')));
create table projects (id integer primary key, organization_id integer not null references organizations(id), status varchar(12) not null check (status in ('PLANNED','ACTIVE','ON_HOLD','COMPLETED','CANCELLED')));
insert into organizations values (1,'Workspace A'),(2,'Workspace B');
insert into memberships values (1,1,'OWNER'),(2,2,'MEMBER');
insert into projects values (1,1,'ACTIVE'),(2,2,'PLANNED');
create table public.recovery_checks (
    id integer primary key,
    state varchar(16) not null default 'OPEN',
    amount numeric(10,2) not null,
    note varchar(30),
    constraint recovery_state check (state in ('OPEN','CLOSED')),
    constraint recovery_amount check (amount >= 0),
    constraint recovery_note check (note is null or length(note) <= 20)
);
insert into public.recovery_checks values (1,'OPEN',12.50,null),(2,'CLOSED',0,'verified');
alter table public.recovery_checks add constraint recovery_amount_ceiling check (amount <= 1000) not valid;
create index recovery_open_idx on public.recovery_checks (state) where state = 'OPEN';
-- Verify the fixture actually enforces its enum check before testing the dump.
do $$
begin
    begin
        insert into public.recovery_checks values (3,'INVALID',1,null);
        raise exception 'CHECK did not reject invalid state';
    exception when check_violation then
        null;
    end;
end $$;
