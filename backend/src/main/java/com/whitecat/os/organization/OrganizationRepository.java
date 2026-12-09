package com.whitecat.os.organization;

import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    boolean existsBySlug(String slug);

    @Query(value = "select 1 from organizations where id = :orgId for no key update", nativeQuery = true)
    Integer lockMembershipChanges(@Param("orgId") UUID organizationId);
}
