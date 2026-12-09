package com.whitecat.os.finance;

import com.whitecat.os.common.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "invoices")
public class Invoice extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "project_id")
    private UUID projectId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status = InvoiceStatus.DRAFT;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    private String notes;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Invoice() {
    }

    public Invoice(UUID organizationId, String number, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.number = number;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(UUID companyId, UUID projectId, LocalDate issueDate, LocalDate dueDate, String notes) {
        this.companyId = companyId;
        this.projectId = projectId;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.notes = notes;
    }

    /** paid_at is derived from status (the database enforces that they agree). */
    public void changeStatus(InvoiceStatus newStatus, Instant now) {
        this.status = newStatus;
        this.paidAt = newStatus == InvoiceStatus.PAID ? now : null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getNumber() {
        return number;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public boolean isDemo() {
        return demo;
    }
}
