package com.whitecat.os.ai;

import com.whitecat.os.ai.LlmClient.RawAction;
import com.whitecat.os.project.TaskPriority;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Validates task suggestions returned by the model. */
final class AiProposals {

    private AiProposals() {
    }

    /** Reject invalid or cross-organization task suggestions. */
    static List<AiProposal> sanitize(List<RawAction> rawActions, Predicate<UUID> projectExists, LocalDate today) {
        List<AiProposal> proposals = new ArrayList<>();
        Set<String> seenTasks = new HashSet<>();
        for (RawAction action : rawActions) {
            if (action == null || !"CREATE_TASK".equals(action.type())) {
                continue;
            }
            UUID projectId = parseUuid(action.projectId());
            String title = AiContextFormatter.clean(action.title(), 200);
            if (projectId == null || title.isEmpty() || !projectExists.test(projectId)) {
                continue;
            }
            if (!seenTasks.add(projectId + "|" + title.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String description = AiContextFormatter.clean(action.description(), 2000);
            String reason = AiContextFormatter.clean(action.reason(), 500);
            proposals.add(new AiProposal(projectId, title, description.isEmpty() ? null : description,
                    parsePriority(action.priority()), parseDate(action.dueDate(), today), reason.isEmpty() ? null : reason));
        }
        return proposals;
    }

    private static UUID parseUuid(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static TaskPriority parsePriority(String value) {
        if (value != null) {
            try {
                return TaskPriority.valueOf(value.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Unknown priorities use the default.
            }
        }
        return TaskPriority.MEDIUM;
    }

    private static LocalDate parseDate(String value, LocalDate today) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(value.strip());
            return date.isBefore(today) ? null : date;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
