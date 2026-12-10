-- Match the tenant-scoped pipeline board, task progress and token cleanup queries.
-- Keep historical migrations unchanged; measure the plans on representative data.
create index ix_deals_org_stage_updated on deals (organization_id, stage_id, updated_at desc, id);
create index ix_tasks_org_project_status on tasks (organization_id, project_id, status);
create index ix_invoices_org_paid_at on invoices (organization_id, paid_at) where status = 'PAID';
create index ix_refresh_tokens_expires on refresh_tokens (expires_at);
