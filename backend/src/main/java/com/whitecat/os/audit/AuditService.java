package com.whitecat.os.audit;

import com.whitecat.os.common.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final int MAX_SUMMARY = 300;

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Joins the caller's transaction, so an audit entry exists if and only if the change committed. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void record(UUID organizationId, UUID actorId, String action, String entityType,
                       UUID entityId, String summary) {
        String safeSummary = summary == null ? null
                : (summary.length() > MAX_SUMMARY ? summary.substring(0, MAX_SUMMARY) : summary);
        repository.save(new AuditLog(organizationId, actorId, action, entityType, entityId, safeSummary));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntryView> list(UUID organizationId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.of(repository.findEntries(organizationId, PageRequest.of(Math.max(page, 0), safeSize)));
    }
}
