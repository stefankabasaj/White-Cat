package com.whitecat.os.automation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AutomationDtos {

    private AutomationDtos() {
    }

    public record RuleRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 120, message = "Name must be at most 120 characters") String name,
            boolean enabled,
            @Min(value = 0, message = "Days overdue cannot be negative")
            @Max(value = 365, message = "Days overdue must be at most 365") int minDaysOverdue,
            @NotNull(message = "Choose the project that receives the task") UUID projectId,
            @NotBlank(message = "Task title is required")
            @Size(max = 200, message = "Task title must be at most 200 characters") String taskTitle,
            @NotNull(message = "Priority is required") String taskPriority) {
    }

    /** paused = the rule's project was deleted, so it cannot create tasks until a new project is chosen. */
    public record RuleView(UUID id, String name, boolean enabled, String trigger, int minDaysOverdue,
                           UUID projectId, String projectName, String taskTitle, String taskPriority,
                           boolean paused, long runCount, Instant createdAt, Instant updatedAt) {
    }

    public record RunView(UUID id, UUID ruleId, String ruleName, String subjectLabel, UUID taskId,
                          String taskTitle, Instant createdAt) {
    }

    public record RunResult(int rulesChecked, int tasksCreated) {
    }
}
