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
     * cannot both advance the counter from the same value. NO KEY UPDATE does not block inserts that reference the organization.
     */
    @Query(value = "select 1 from organizations where id = :orgId for no key update", nativeQuery = true)
    Integer lockNumbering(@Param("orgId") UUID organizationId);

    // Read and advance the durable counter while holding the organization lock.
    @Query(value = "select last_invoice_number from organizations where id = :orgId", nativeQuery = true)
    long lastNumber(@Param("orgId") UUID organizationId);

    @Modifying
    @Query(value = "update organizations set last_invoice_number = :number where id = :orgId", nativeQuery = true)
    int advanceNumber(@Param("orgId") UUID organizationId, @Param("number") long number);

    /** Items go with their invoice (ON DELETE CASCADE in the schema). */
    @Modifying
    @Query("delete from Invoice i where i.organizationId = :orgId and i.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
