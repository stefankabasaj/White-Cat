package com.whitecat.os.ai;

import com.whitecat.os.project.TaskPriority;
import java.time.LocalDate;
import java.util.UUID;

/** A validated suggestion (every field already checked against this organization's data) ready to be stored. */
record AiProposal(UUID projectId, String title, String description, TaskPriority priority, LocalDate dueDate,
                  String reason) {
}
