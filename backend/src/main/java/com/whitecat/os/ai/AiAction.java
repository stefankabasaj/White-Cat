package com.whitecat.os.ai;

import com.whitecat.os.project.TaskPriority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A proposal from the model. It is inert data until a person approves it; status changes happen only through
 * the conditional updates in {@link AiActionRepository}, so two people cannot both approve the same proposal.
 */
@Entity
@Table(name = "ai_actions")
public class AiAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AiActionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AiActionStatus status = AiActionStatus.PENDING;

    @Column(name = "project_id", updatable = false)
    private UUID projectId;

    @Column(nullable = false, updatable = false)
    private String title;

    @Column(updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TaskPriority priority;

    @Column(name = "due_date", updatable = false)
    private LocalDate dueDate;

    @Column(updatable = false)
    private String reason;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "result_task_id")
    private UUID resultTaskId;

    private String error;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AiAction() {
    }

    public AiAction(UUID organizationId, UUID requestId, UUID projectId, String title, String description,
                    TaskPriority priority, LocalDate dueDate, String reason) {
        this.organizationId = organizationId;
        this.requestId = requestId;
        this.type = AiActionType.CREATE_TASK;
        this.projectId = projectId;
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.dueDate = dueDate;
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public AiActionType getType() {
        return type;
    }

    public AiActionStatus getStatus() {
        return status;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getReason() {
        return reason;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public UUID getResultTaskId() {
        return resultTaskId;
    }

    public String getError() {
        return error;
    }
}
