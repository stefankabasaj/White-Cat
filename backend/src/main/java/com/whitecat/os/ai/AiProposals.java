package com.whitecat.os.ai;

import com.whitecat.os.ai.LlmClient.RawAction;
import com.whitecat.os.project.TaskPriority;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Validation of the model's suggestions. Pure Java (no Spring), so it is unit-tested directly. */
final class AiProposals {

    private AiProposals() {
    }

    /**
     * Keeps only well-formed CREATE_TASK suggestions that point at a project of this organization. Anything the
     * model got wrong (made-up project id, empty title, unknown type, bad date or priority) is dropped or
     * defaulted, never trusted.
     */
    static List<AiProposal> sanitize(List<RawAction> raw, Predicate<UUID> projectExists, LocalDate today) {
        List<AiProposal> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RawAction a : raw) {
            if (a == null || !"CREATE_TASK".equals(a.type())) {
                continue;
            }
            UUID projectId = parseUuid(a.projectId());
            String title = AiContextFormatter.clean(a.title(), 200);
            if (projectId == null || title.isEmpty() || !projectExists.test(projectId)) {
                continue;
            }
            if (!seen.add(projectId + "|" + title.toLowerCase())) {
                continue;
            }
            String description = AiContextFormatter.clean(a.description(), 2000);
            String reason = AiContextFormatter.clean(a.reason(), 500);
            out.add(new AiProposal(projectId, title, description.isEmpty() ? null : description,
                    parsePriority(a.priority()), parseDate(a.dueDate(), today), reason.isEmpty() ? null : reason));
        }
        return out;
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
                return TaskPriority.valueOf(value.strip().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // fall through to the default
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
