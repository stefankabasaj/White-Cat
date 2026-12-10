package com.whitecat.os.organization;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    Optional<Membership> findByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    boolean existsByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    /** Resolve an enabled member in one query; never use a role from the access token. */
    @Query("""
            select new com.whitecat.os.common.CurrentUser(u.id, m.organizationId, m.role, u.email, u.credentialVersion)
            from Membership m join com.whitecat.os.identity.User u on u.id = m.userId
            where m.userId = :userId and m.organizationId = :orgId and u.enabled = true
            """)
    Optional<CurrentUser> findEnabledPrincipal(@Param("userId") UUID userId, @Param("orgId") UUID organizationId);

    List<Membership> findByUserIdOrderByCreatedAtAsc(UUID userId);

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndRole(UUID organizationId, Role role);

    @Query("""
            select new com.whitecat.os.organization.MemberView(u.id, u.email, u.fullName, m.role, m.createdAt)
            from Membership m join com.whitecat.os.identity.User u on u.id = m.userId
            where m.organizationId = :orgId
            order by m.createdAt asc
            """)
    List<MemberView> findMembers(@Param("orgId") UUID organizationId);
}
