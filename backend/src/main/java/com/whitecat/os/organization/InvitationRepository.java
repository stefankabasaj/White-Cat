package com.whitecat.os.organization;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    Optional<Invitation> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Open = neither accepted nor revoked (may still be expired). */
    List<Invitation> findByOrganizationIdAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(UUID organizationId);

    Optional<Invitation> findByOrganizationIdAndEmailAndAcceptedAtIsNullAndRevokedAtIsNull(UUID organizationId,
                                                                                          String email);

    @Query("""
            select count(i) from Invitation i
            where i.organizationId = :orgId and i.acceptedAt is null and i.revokedAt is null
              and i.expiresAt > :now
            """)
    long countPending(@Param("orgId") UUID organizationId, @Param("now") Instant now);
}
