-- Match the stable order used by audit pagination and dashboard activity.
create index ix_audit_log_org_created_id
    on audit_log (organization_id, created_at desc, id);
