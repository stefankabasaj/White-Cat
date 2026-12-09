package com.whitecat.os.automation;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.automation.AutomationDtos.RunResult;
import com.whitecat.os.project.Task;
import com.whitecat.os.project.TaskPriority;
import com.whitecat.os.project.TaskRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Claims each rule/invoice pair and creates its task atomically to prevent duplicate follow-ups. */
@Component
public class AutomationEngine {

    private static final Logger log = LoggerFactory.getLogger(AutomationEngine.class);
    static final int BATCH = 50;

    private static final String RULES_SQL = """
            select id, organization_id, name, min_days_overdue, project_id, task_title, task_priority, created_by
            from automation_rules
            where enabled and project_id is not null and trigger = 'INVOICE_OVERDUE'
            %s
            order by created_at
            """;

    private static final String ELIGIBLE_INVOICES_SQL = """
            select i.id, i.number, c.name as client, (current_date - i.due_date) as days_overdue
            from invoices i
            left join companies c on c.organization_id = i.organization_id and c.id = i.company_id
            where i.organization_id = :org and i.status = 'SENT'
              and (current_date - i.due_date) >= greatest(:minDays, 1)
              and not exists (select 1 from automation_runs r
                              where r.rule_id = :rule and r.subject_id = i.id)
            """;

    private static final String CANDIDATES_SQL = ELIGIBLE_INVOICES_SQL + """
            order by i.due_date, i.id
            limit %d
            """.formatted(BATCH);

    private static final String LOCK_CANDIDATE_SQL = ELIGIBLE_INVOICES_SQL + """
            and i.id = :invoice
            for no key update of i
            """;

    private static final String CLAIM_SQL = """
            insert into automation_runs (id, organization_id, rule_id, subject_id, subject_label)
            values (:id, :org, :rule, :subject, :label)
            on conflict (rule_id, subject_id) do nothing
            """;

    private record Rule(UUID id, UUID organizationId, String name, int minDays, UUID projectId, String taskTitle,
                         TaskPriority priority, UUID createdBy) {
    }

    private record Candidate(UUID id, String number, String client, long daysOverdue) {
    }

    private static final RowMapper<Rule> RULE_MAPPER = (rs, i) -> new Rule(rs.getObject("id", UUID.class), rs.getObject("organization_id", UUID.class),
                        rs.getString("name"), rs.getInt("min_days_overdue"), rs.getObject("project_id", UUID.class),
                        rs.getString("task_title"), TaskPriority.valueOf(rs.getString("task_priority")),
                        rs.getObject("created_by", UUID.class));
    private static final RowMapper<Candidate> CANDIDATE_MAPPER = (rs, i) -> new Candidate(rs.getObject("id", UUID.class), rs.getString("number"),
                            rs.getString("client"), rs.getLong("days_overdue"));

    private final NamedParameterJdbcTemplate jdbc;
    private final TaskRepository tasks;
    private final AuditService audit;
    private final TransactionTemplate tx;

    public AutomationEngine(NamedParameterJdbcTemplate jdbc, TaskRepository tasks, AuditService audit,
                            TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tasks = tasks;
        this.audit = audit;
        this.tx = tx;
    }

    /** A null organization ID runs rules for all organizations. */
    public RunResult run(UUID organizationId) {
        String sql = RULES_SQL.formatted(organizationId == null ? "" : "and organization_id = :org");
        List<Rule> rules = jdbc.query(sql, new MapSqlParameterSource("org", organizationId),
                RULE_MAPPER);
        int created = 0;
        for (Rule rule : rules) {
            List<Candidate> candidates = jdbc.query(CANDIDATES_SQL,
                    new MapSqlParameterSource("org", rule.organizationId()).addValue("rule", rule.id())
                            .addValue("minDays", rule.minDays()),
                    CANDIDATE_MAPPER);
            for (Candidate candidate : candidates) {
                try {
                    if (processCandidate(rule.organizationId(), rule.id(), candidate.id())) {
                        created++;
                    }
                } catch (RuntimeException e) {
                    // Continue processing; the failed claim rolls back and can be retried.
                    log.warn("Automation {} failed for invoice {}: {}", rule.id(), candidate.number(), e.toString());
                }
            }
        }
        return new RunResult(rules.size(), created);
    }

    /**
     * Recheck eligibility under row locks; the scheduler's candidate list may already be stale.
     * All workers lock the rule before the invoice, then claim and create the task in one transaction.
     */
    boolean processCandidate(UUID organizationId, UUID ruleId, UUID invoiceId) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            List<Rule> currentRules = jdbc.query(
                    RULES_SQL.formatted("and organization_id = :org and id = :rule") + " for no key update",
                    new MapSqlParameterSource("org", organizationId).addValue("rule", ruleId), RULE_MAPPER);
            if (currentRules.isEmpty()) {
                return false;
            }
            Rule rule = currentRules.getFirst();
            List<Candidate> current = jdbc.query(LOCK_CANDIDATE_SQL,
                    new MapSqlParameterSource("org", organizationId).addValue("rule", ruleId)
                            .addValue("minDays", rule.minDays()).addValue("invoice", invoiceId), CANDIDATE_MAPPER);
            return !current.isEmpty() && handle(rule, current.getFirst());
        }));
    }

    private boolean handle(Rule rule, Candidate candidate) {
        UUID runId = UUID.randomUUID();
        String label = candidate.number().length() > 120 ? candidate.number().substring(0, 120) : candidate.number();
        int claimed = jdbc.update(CLAIM_SQL, new MapSqlParameterSource("id", runId).addValue("org", rule.organizationId())
                .addValue("rule", rule.id()).addValue("subject", candidate.id()).addValue("label", label));
        if (claimed == 0) {
            return false;
        }
        Task task = new Task(rule.organizationId(), rule.projectId(), rule.createdBy(), false);
        task.apply(AutomationTemplates.renderTitle(rule.taskTitle(), candidate.number(), candidate.client(),
                candidate.daysOverdue()),
                "Created by automation \"" + rule.name() + "\" because invoice " + label + " is "
                        + candidate.daysOverdue() + " day(s) overdue.",
                rule.priority(), null, LocalDate.now());
        tasks.saveAndFlush(task);
        jdbc.update("update automation_runs set task_id = :task where id = :id",
                new MapSqlParameterSource("task", task.getId()).addValue("id", runId));
        audit.record(rule.organizationId(), null, "automation.fired", "task", task.getId(),
                "Automation " + rule.name() + " created a task for invoice " + label);
        return true;
    }
}
