package com.whitecat.os.crm;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContactRepository extends JpaRepository<Contact, UUID>, JpaSpecificationExecutor<Contact> {

    Optional<Contact> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Contact> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

    @Modifying
    @Query("delete from Contact c where c.organizationId = :orgId and c.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
