-- Automation engine SQL exercised on PostgreSQL 16 (psql, inside a rolled-back transaction). Assumes two seeded organizations aa/bb as in the other scripts here.
\set ON_ERROR_STOP on
begin;
insert into projects(id,organization_id,name) values ('00000000-0000-0000-0000-0000000000d3','00000000-0000-0000-0000-0000000000aa','AP') on conflict do nothing;
insert into automation_rules(id,organization_id,name,task_title,project_id) values ('00000000-0000-0000-0000-0000000000a1','00000000-0000-0000-0000-0000000000aa','R','Chase','00000000-0000-0000-0000-0000000000d3');
\echo '--- RULES_SQL (all orgs, then one org)'
select id, organization_id, name, min_days_overdue, project_id, task_title, task_priority, created_by from automation_rules where enabled and project_id is not null and trigger = 'INVOICE_OVERDUE' order by created_at;
select id from automation_rules where enabled and project_id is not null and trigger = 'INVOICE_OVERDUE' and organization_id = '00000000-0000-0000-0000-0000000000bb';
\echo '--- RULE_SELECT'
select r.id, r.name, r.enabled, r.trigger, r.min_days_overdue, r.project_id, p.name as project_name, r.task_title, r.task_priority, r.created_at, r.updated_at,
 (select count(*) from automation_runs u where u.organization_id = r.organization_id and u.rule_id = r.id) as run_count
 from automation_rules r left join projects p on p.organization_id = r.organization_id and p.id = r.project_id where r.organization_id='00000000-0000-0000-0000-0000000000aa' order by r.created_at desc limit 200;
\echo '--- task delete nulls run.task_id'
insert into tasks(id,organization_id,project_id,title) values ('00000000-0000-0000-0000-0000000000c1','00000000-0000-0000-0000-0000000000aa','00000000-0000-0000-0000-0000000000d3','T');
insert into automation_runs(id,organization_id,rule_id,subject_id,subject_label,task_id) values ('00000000-0000-0000-0000-0000000000b1','00000000-0000-0000-0000-0000000000aa','00000000-0000-0000-0000-0000000000a1','00000000-0000-0000-0000-0000000000e9','X','00000000-0000-0000-0000-0000000000c1');
delete from tasks where id='00000000-0000-0000-0000-0000000000c1';
select task_id is null as task_nulled, count(*) from automation_runs where id='00000000-0000-0000-0000-0000000000b1' group by 1;
\echo '--- runs list query'
select u.id, u.rule_id, r.name as rule_name, u.subject_label, u.task_id, t.title, u.created_at from automation_runs u join automation_rules r on r.organization_id=u.organization_id and r.id=u.rule_id left join tasks t on t.organization_id=u.organization_id and t.id=u.task_id where u.organization_id='00000000-0000-0000-0000-0000000000aa' order by u.created_at desc, u.id limit 10 offset 0;
rollback;
