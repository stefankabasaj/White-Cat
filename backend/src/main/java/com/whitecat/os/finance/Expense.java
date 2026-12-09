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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "expenses")
public class Expense extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExpenseCategory category = ExpenseCategory.OTHER;

    private String vendor;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Expense() {
    }

    public Expense(UUID organizationId, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(String description, ExpenseCategory category, String vendor, BigDecimal amount,
                      LocalDate expenseDate, UUID projectId) {
        this.description = description;
        this.category = category;
        this.vendor = vendor;
        this.amount = amount;
        this.expenseDate = expenseDate;
        this.projectId = projectId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getDescription() {
        return description;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public String getVendor() {
        return vendor;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getExpenseDate() {
        return expenseDate;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public boolean isDemo() {
        return demo;
    }
}
