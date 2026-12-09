package com.whitecat.os.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class FinanceDtos {

    private FinanceDtos() {
    }

    public record ItemRequest(
            @NotBlank(message = "Description is required")
            @Size(max = 300, message = "Description must be at most 300 characters") String description,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.01", message = "Quantity must be greater than zero")
            @Digits(integer = 10, fraction = 2, message = "Quantity has too many digits") BigDecimal quantity,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Unit price has too many digits") BigDecimal unitPrice) {
    }

    /** Status is not part of the request: it only changes through the status endpoint. */
    public record InvoiceRequest(
            UUID companyId,
            UUID projectId,
            @NotNull(message = "Issue date is required") LocalDate issueDate,
            @NotNull(message = "Due date is required") LocalDate dueDate,
            @Size(max = 5000, message = "Notes must be at most 5000 characters") String notes,
            @NotEmpty(message = "Add at least one line item")
            @Size(max = 100, message = "An invoice can have at most 100 line items")
            List<@Valid @NotNull ItemRequest> items) {
    }

    public record InvoiceStatusRequest(@NotNull(message = "Status is required") InvoiceStatus status) {
    }

    public record ItemView(String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {
    }

    /** total is computed from the items; overdue is computed from status and due date (never stored). */
    public record InvoiceView(UUID id, String number, InvoiceStatus status, boolean overdue, UUID companyId,
                              String companyName, UUID projectId, String projectName, LocalDate issueDate,
                              LocalDate dueDate, String notes, BigDecimal total, Instant paidAt,
                              List<ItemView> items, boolean demo, Instant createdAt, Instant updatedAt) {
    }

    public record ExpenseRequest(
            @NotBlank(message = "Description is required")
            @Size(max = 200, message = "Description must be at most 200 characters") String description,
            @NotNull(message = "Category is required") ExpenseCategory category,
            @Size(max = 160, message = "Vendor must be at most 160 characters") String vendor,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            @Digits(integer = 12, fraction = 2, message = "Amount has too many digits") BigDecimal amount,
            @NotNull(message = "Date is required") LocalDate expenseDate,
            UUID projectId) {
    }

    public record ExpenseView(UUID id, String description, ExpenseCategory category, String vendor,
                              BigDecimal amount, LocalDate expenseDate, UUID projectId, String projectName,
                              boolean demo, Instant createdAt, Instant updatedAt) {
    }

    public record MonthlyFinance(String month, BigDecimal received, BigDecimal spent) {
    }

    public record FinanceSummary(String currency, BigDecimal outstanding, long outstandingCount,
                                 BigDecimal overdue, long overdueCount, BigDecimal receivedThisMonth,
                                 BigDecimal spentThisMonth, BigDecimal netThisMonth, BigDecimal draftTotal,
                                 List<MonthlyFinance> months) {
    }
}
