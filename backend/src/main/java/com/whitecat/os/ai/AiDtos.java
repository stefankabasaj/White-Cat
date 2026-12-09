package com.whitecat.os.ai;

import com.whitecat.os.project.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AiDtos {

    private AiDtos() {
    }

    public record AskRequest(
            @NotBlank(message = "Write a request first")
            @Size(max = 4000, message = "The request must be at most 4000 characters") String prompt) {
    }

    public record AiStatus(boolean configured, String model, int monthlyLimit, long usedThisMonth) {
    }

    public record AiActionView(UUID id, AiActionType type, AiActionStatus status, UUID projectId,
                               String projectName, String title, String description, TaskPriority priority,
                               LocalDate dueDate, String reason, String decidedByName, Instant decidedAt,
                               UUID resultTaskId, String error) {
    }

    public record AiRequestView(UUID id, String prompt, String reply, AiRequestStatus status, String error,
                                String model, int inputTokens, int outputTokens, String userName,
                                Instant createdAt, List<AiActionView> actions) {
    }
}
