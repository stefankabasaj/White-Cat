package com.whitecat.os.crm;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CrmDtos {

    private CrmDtos() {
    }

    // ---- companies ----

    public record CompanyRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 160, message = "Name must be at most 160 characters")
            String name,
            @NotNull(message = "Type is required") CompanyType type,
            @Size(max = 255, message = "Website is too long") String website,
            @Size(max = 80, message = "Industry must be at most 80 characters") String industry,
            @Email(message = "Enter a valid email address")
            @Size(max = 320, message = "Email is too long") String email,
            @Size(max = 40, message = "Phone must be at most 40 characters") String phone,
            @Size(max = 5000, message = "Notes must be at most 5000 characters") String notes) {
    }

    public record CompanyView(UUID id, String name, CompanyType type, String website, String industry,
                              String email, String phone, String notes, boolean demo,
                              Instant createdAt, Instant updatedAt) {
        public static CompanyView from(Company c) {
            return new CompanyView(c.getId(), c.getName(), c.getType(), c.getWebsite(), c.getIndustry(),
                    c.getEmail(), c.getPhone(), c.getNotes(), c.isDemo(), c.getCreatedAt(), c.getUpdatedAt());
        }
    }

    // ---- contacts ----

    public record ContactRequest(
            UUID companyId,
            @NotBlank(message = "First name is required")
            @Size(max = 80, message = "First name must be at most 80 characters") String firstName,
            @NotBlank(message = "Last name is required")
            @Size(max = 80, message = "Last name must be at most 80 characters") String lastName,
            @Email(message = "Enter a valid email address")
            @Size(max = 320, message = "Email is too long") String email,
            @Size(max = 40, message = "Phone must be at most 40 characters") String phone,
            @Size(max = 120, message = "Job title must be at most 120 characters") String jobTitle,
            @Size(max = 5000, message = "Notes must be at most 5000 characters") String notes) {
    }

    public record ContactView(UUID id, UUID companyId, String companyName, String firstName, String lastName,
                              String email, String phone, String jobTitle, String notes, boolean demo,
                              Instant createdAt, Instant updatedAt) {
    }

    // ---- pipeline & deals ----

    public record StageView(UUID id, String name, int position, StageKind kind, int probability) {
        public static StageView from(PipelineStage s) {
            return new StageView(s.getId(), s.getName(), s.getPosition(), s.getKind(), s.getProbability());
        }
    }

    public record DealRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 200, message = "Title must be at most 200 characters") String title,
            UUID companyId,
            UUID contactId,
            @NotNull(message = "Stage is required") UUID stageId,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0", message = "Amount cannot be negative")
            @Digits(integer = 12, fraction = 2, message = "Amount supports up to 12 digits and 2 decimals")
            BigDecimal amount,
            LocalDate expectedCloseDate,
            UUID ownerId,
            @Size(max = 5000, message = "Notes must be at most 5000 characters") String notes) {
    }

    public record MoveDealRequest(@NotNull(message = "Stage is required") UUID stageId) {
    }

    public record DealView(UUID id, String title, UUID companyId, String companyName, UUID contactId,
                           String contactName, UUID stageId, String stageName, StageKind stageKind,
                           BigDecimal amount, LocalDate expectedCloseDate, Instant closedAt,
                           UUID ownerId, String ownerName, String notes, boolean demo,
                           Instant createdAt, Instant updatedAt) {
    }

    public record BoardColumn(StageView stage, long dealCount, BigDecimal totalAmount, List<DealView> deals) {
    }
}
