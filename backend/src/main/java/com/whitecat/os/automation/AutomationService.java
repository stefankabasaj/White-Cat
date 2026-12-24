package com.whitecat.os.automation;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.automation.AutomationDtos.RuleRequest;
import com.whitecat.os.automation.AutomationDtos.RuleView;
import com.whitecat.os.automation.AutomationDtos.RunView;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.project.ProjectRepository;
import com.whitecat.os.project.TaskPriority;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rule CRUD and run history. Every statement is scoped by organization_id taken from the caller. */
@Service
public class AutomationService {

    private static final String RULE_SELECT = """
            select r.id, r.name, r.enabled, r.trigger, r.min_days_overdue, r.project_id, p.name as project_name,
                   r.task_title, r.task_priority, r.created_at, r.updated_at,
                   (select count(*) from automation_runs u where u.organization_id = r.organization_id
                      and u.rule_id = r.id) as run_count
            from automation_rules r
            left join projects p on p.organization_id = r.organization_id and p.id = r.project_id
            """;

    private static final RowMapper<RuleView> RULE_MAPPER = (rs, i) -> new RuleView(
            rs.getObject("id", UUID.class), rs.getString("name"), rs.getBoolean("enabled"), rs.getString("trigger"),
            rs.getInt("min_days_overdue"), rs.getObject("project_id", UUID.class), rs.getString("project_name"),
            rs.getString("task_title"), rs.getString("task_priority"), rs.getObject("project_id") == null,
            rs.getLong("run_count"), instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")));

    private final NamedParameterJdbcTemplate jdbc;
    private final ProjectRepository projects;
    private final AuditService audit;

    public AutomationService(NamedParameterJdbcTemplate jdbc, ProjectRepository projects, AuditService audit) {
        this.jdbc = jdbc;
        this.projects = projects;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<RuleView> list(UUID organizationId) {
        return jdbc.query(RULE_SELECT + " where r.organization_id = :org order by r.created_at desc limit 200",
                new MapSqlParameterSource("org", organizationId), RULE_MAPPER);
    }

    @Transactional
    public RuleView create(CurrentUser actor, RuleRequest request) {
        UUID orgId = actor.organizationId();
        TaskPriority priority = validate(orgId, request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into automation_rules (id, organization_id, name, enabled, min_days_overdue, project_id,
                                              task_title, task_priority, created_by)
                values (:id, :org, :name, :enabled, :days, :project, :title, :priority, :actor)
                """, params(orgId, request, priority).addValue("id", id).addValue("actor", actor.userId()));
        audit.record(orgId, actor.userId(), "automation.created", "automation", id,
                "Created automation " + request.name().trim());
        return require(orgId, id);
    }

    @Transactional
    public RuleView update(CurrentUser actor, UUID id, RuleRequest request) {
        UUID orgId = actor.organizationId();
        require(orgId, id);
        TaskPriority priority = validate(orgId, request);
        jdbc.update("""
                update automation_rules set name = :name, enabled = :enabled, min_days_overdue = :days,
                       project_id = :project, task_title = :title, task_priority = :priority, updated_at = now()
                where organization_id = :org and id = :id
                """, params(orgId, request, priority).addValue("id", id));
        audit.record(orgId, actor.userId(), "automation.updated", "automation", id,
                "Updated automation " + request.name().trim());
        return require(orgId, id);
    }

    @Transactional
    public void delete(CurrentUser actor, UUID id) {
        RuleView rule = require(actor.organizationId(), id);
        jdbc.update("delete from automation_rules where organization_id = :org and id = :id",
                new MapSqlParameterSource("org", actor.organizationId()).addValue("id", id));
        audit.record(actor.organizationId(), actor.userId(), "automation.deleted", "automation", id,
                "Deleted automation " + rule.name());
    }

    @Transactional(readOnly = true)
    public PageResponse<RunView> runs(UUID organizationId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        MapSqlParameterSource parameters = new MapSqlParameterSource("org", organizationId)
                .addValue("limit", safeSize).addValue("offset", (long) safePage * safeSize);
        List<RunView> items = jdbc.query("""
                select u.id, u.rule_id, r.name as rule_name, u.subject_label, u.task_id, t.title as task_title,
                       u.created_at
                from automation_runs u
                join automation_rules r on r.organization_id = u.organization_id and r.id = u.rule_id
                left join tasks t on t.organization_id = u.organization_id and t.id = u.task_id
                where u.organization_id = :org
                order by u.created_at desc, u.id limit :limit offset :offset
                """, parameters, (rs, i) -> new RunView(rs.getObject("id", UUID.class), rs.getObject("rule_id", UUID.class),
                rs.getString("rule_name"), rs.getString("subject_label"), rs.getObject("task_id", UUID.class),
                rs.getString("task_title"), instant(rs.getTimestamp("created_at"))));
        Long total = jdbc.queryForObject("select count(*) from automation_runs where organization_id = :org",
                new MapSqlParameterSource("org", organizationId), Long.class);
        long totalItems = total == null ? 0 : total;
        return new PageResponse<>(items, safePage, safeSize, totalItems, (int) Math.ceil(totalItems / (double) safeSize));
    }

    private RuleView require(UUID organizationId, UUID id) {
        List<RuleView> found = jdbc.query(RULE_SELECT + " where r.organization_id = :org and r.id = :id",
                new MapSqlParameterSource("org", organizationId).addValue("id", id), RULE_MAPPER);
        if (found.isEmpty()) {
            throw ApiException.notFound("Automation");
        }
        return found.get(0);
    }

    private TaskPriority validate(UUID organizationId, RuleRequest request) {
        if (!projects.existsByIdAndOrganizationId(request.projectId(), organizationId)) {
            throw ApiException.badRequest("INVALID_PROJECT", "The selected project does not exist");
        }
        try {
            return TaskPriority.valueOf(request.taskPriority());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_PRIORITY", "Priority must be LOW, MEDIUM or HIGH");
        }
    }

    private static MapSqlParameterSource params(UUID orgId, RuleRequest request, TaskPriority priority) {
        return new MapSqlParameterSource("org", orgId).addValue("name", request.name().trim())
                .addValue("enabled", request.enabled()).addValue("days", request.minDaysOverdue())
                .addValue("project", request.projectId()).addValue("title", request.taskTitle().trim())
                .addValue("priority", priority.name());
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
