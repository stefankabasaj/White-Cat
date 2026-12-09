package com.whitecat.os.project;

import com.whitecat.os.common.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "projects")
public class Project extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectStatus status;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    private BigDecimal budget;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Project() {
    }

    public Project(UUID organizationId, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(String name, String description, ProjectStatus status, UUID companyId, UUID ownerId,
                      LocalDate startDate, LocalDate dueDate, BigDecimal budget) {
        this.name = name;
        this.description = description;
        this.status = status;
        this.companyId = companyId;
        this.ownerId = ownerId;
        this.startDate = startDate;
        this.dueDate = dueDate;
        this.budget = budget;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public boolean isDemo() {
        return demo;
    }
}
