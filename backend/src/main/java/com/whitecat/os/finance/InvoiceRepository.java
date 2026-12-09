package com.whitecat.os.finance;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.organizationId = :orgId")
    Optional<Invoice> findForUpdate(@Param("id") UUID id, @Param("orgId") UUID organizationId);

    /**
     * Serializes invoice numbering per organization for the rest of the transaction, so two concurrent creates
     * cannot both compute the same max+1. NO KEY UPDATE does not block inserts that reference the organization.
     */
    @Query(value = "select 1 from organizations where id = :orgId for no key update", nativeQuery = true)
    Integer lockNumbering(@Param("orgId") UUID organizationId);

    /** Highest numeric suffix of this organization's INV-nnnn numbers (0 when there are none). */
    @Query(value = """
            select coalesce(max(cast(substring(number from 5) as integer)), 0)
            from invoices where organization_id = :orgId and number ~ '^INV-[0-9]{1,9}$'
            """, nativeQuery = true)
    int highestNumber(@Param("orgId") UUID organizationId);

    /** Items go with their invoice (ON DELETE CASCADE in the schema). */
    @Modifying
    @Query("delete from Invoice i where i.organizationId = :orgId and i.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
