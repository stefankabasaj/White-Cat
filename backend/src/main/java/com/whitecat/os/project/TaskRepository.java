package com.whitecat.os.project;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    Optional<Task> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Task t where t.id = :id and t.organizationId = :orgId")
    Optional<Task> findForUpdate(@Param("id") UUID id, @Param("orgId") UUID organizationId);

    /** One row per (project, status) with its task count: lets the project list show progress without N+1. */
    @Query("""
            select t.projectId, t.status, count(t)
            from Task t
            where t.organizationId = :orgId and t.projectId in :projectIds
            group by t.projectId, t.status
            """)
    List<Object[]> countByProjectAndStatus(@Param("orgId") UUID organizationId,
                                           @Param("projectIds") Collection<UUID> projectIds);
}
