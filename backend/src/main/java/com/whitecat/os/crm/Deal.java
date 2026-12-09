package com.whitecat.os.crm;

import com.whitecat.os.common.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "deals")
public class Deal extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String title;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "contact_id")
    private UUID contactId;

    @Column(name = "stage_id", nullable = false)
    private UUID stageId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "expected_close_date")
    private LocalDate expectedCloseDate;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "owner_id")
    private UUID ownerId;

    private String notes;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Deal() {
    }

    public Deal(UUID organizationId, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(String title, UUID companyId, UUID contactId, BigDecimal amount,
                      LocalDate expectedCloseDate, UUID ownerId, String notes) {
        this.title = title;
        this.companyId = companyId;
        this.contactId = contactId;
        this.amount = amount;
        this.expectedCloseDate = expectedCloseDate;
        this.ownerId = ownerId;
        this.notes = notes;
    }

    public void setStageId(UUID stageId) {
        this.stageId = stageId;
    }

    public void setClosedAt(Instant closedAt) {
        this.closedAt = closedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getTitle() {
        return title;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getContactId() {
        return contactId;
    }

    public UUID getStageId() {
        return stageId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getExpectedCloseDate() {
        return expectedCloseDate;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isDemo() {
        return demo;
    }
}
