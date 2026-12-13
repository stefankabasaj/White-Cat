package com.whitecat.os.audit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    @Query(value = """
            select new com.whitecat.os.audit.AuditEntryView(a.id, a.action, a.entityType, a.entityId,
                                                            a.summary, a.createdAt, u.fullName)
            from AuditLog a left join com.whitecat.os.identity.User u on u.id = a.actorId
            where a.organizationId = :orgId
            order by a.createdAt desc, a.id
            """,
            countQuery = "select count(a) from AuditLog a where a.organizationId = :orgId")
    Page<AuditEntryView> findEntries(@Param("orgId") UUID organizationId, Pageable pageable);
}
