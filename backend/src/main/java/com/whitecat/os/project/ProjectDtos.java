package com.whitecat.os.project;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record ProjectRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 160, message = "Name must be at most 160 characters") String name,
            @Size(max = 5000, message = "Description must be at most 5000 characters") String description,
            @NotNull(message = "Status is required") ProjectStatus status,
            UUID companyId,
            UUID ownerId,
            LocalDate startDate,
            LocalDate dueDate,
            @DecimalMin(value = "0.00", message = "Budget cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Budget has too many digits") BigDecimal budget) {
    }

    /** Progress is derived from tasks: no stored (and therefore stale-able) percentage. */
    public record ProjectView(UUID id, String name, String description, ProjectStatus status, UUID companyId,
                              String companyName, UUID ownerId, String ownerName, LocalDate startDate,
                              LocalDate dueDate, BigDecimal budget, long taskCount, long doneCount,
                              boolean demo, Instant createdAt, Instant updatedAt) {
    }

    public record TaskRequest(
            @NotNull(message = "Project is required") UUID projectId,
            @NotBlank(message = "Title is required")
            @Size(max = 200, message = "Title must be at most 200 characters") String title,
            @Size(max = 5000, message = "Description must be at most 5000 characters") String description,
            @NotNull(message = "Status is required") TaskStatus status,
            @NotNull(message = "Priority is required") TaskPriority priority,
            UUID assigneeId,
            LocalDate dueDate) {
    }

    public record MoveTaskRequest(@NotNull(message = "Status is required") TaskStatus status) {
    }

    public record TaskView(UUID id, UUID projectId, String projectName, String title, String description,
                           TaskStatus status, TaskPriority priority, UUID assigneeId, String assigneeName,
                           LocalDate dueDate, Instant completedAt, boolean demo,
                           Instant createdAt, Instant updatedAt) {
    }
}
