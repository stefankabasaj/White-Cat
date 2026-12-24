-- Preserve invoice number allocation independently of invoice deletion.
alter table organizations add column last_invoice_number bigint not null default 0
    check (last_invoice_number >= 0);

update organizations o
set last_invoice_number = coalesce((
    select max(cast(substring(i.number from 5) as bigint))
    from invoices i
    where i.organization_id = o.id and i.number ~ '^INV-[0-9]{1,9}$'
), 0);
