package com.whitecat.os.project;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, UUID>, JpaSpecificationExecutor<Project> {

    Optional<Project> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Project> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

    boolean existsByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Tasks go with their project (ON DELETE CASCADE in the schema). */
    @Modifying
    @Query("delete from Project p where p.organizationId = :orgId and p.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
