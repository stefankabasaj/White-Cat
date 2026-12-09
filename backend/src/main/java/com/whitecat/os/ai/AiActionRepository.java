package com.whitecat.os.ai;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiActionRepository extends JpaRepository<AiAction, UUID> {

    Optional<AiAction> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<AiAction> findByOrganizationIdAndRequestIdInOrderByCreatedAtAsc(UUID organizationId,
                                                                        Collection<UUID> requestIds);

    /** Atomically moves PENDING to a decided status. Returns 0 when somebody else decided first. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update AiAction a set a.status = :to, a.decidedBy = :user, a.decidedAt = :now
            where a.id = :id and a.organizationId = :org and a.status = com.whitecat.os.ai.AiActionStatus.PENDING
            """)
    int decide(@Param("id") UUID id, @Param("org") UUID organizationId, @Param("to") AiActionStatus to,
               @Param("user") UUID userId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update AiAction a set a.status = :to, a.resultTaskId = :task, a.error = :error
            where a.id = :id and a.organizationId = :org and a.status = com.whitecat.os.ai.AiActionStatus.APPROVED
            """)
    int finish(@Param("id") UUID id, @Param("org") UUID organizationId, @Param("to") AiActionStatus to,
               @Param("task") UUID taskId, @Param("error") String error);

    /**
     * Records a failed approval in one step (PENDING -> FAILED). Used after the approval transaction rolled back,
     * so the proposal never stays APPROVED without a task. Returns 0 when somebody else decided first.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update AiAction a set a.status = com.whitecat.os.ai.AiActionStatus.FAILED, a.decidedBy = :user,
                a.decidedAt = :now, a.error = :error
            where a.id = :id and a.organizationId = :org and a.status = com.whitecat.os.ai.AiActionStatus.PENDING
            """)
    int failPending(@Param("id") UUID id, @Param("org") UUID organizationId, @Param("user") UUID userId,
                    @Param("now") Instant now, @Param("error") String error);
}
