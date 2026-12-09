package com.whitecat.os.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditEntryView(UUID id, String action, String entityType, UUID entityId,
                             String summary, Instant createdAt, String actorName) {
}
