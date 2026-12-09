package com.whitecat.os.finance;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, UUID> {

    List<InvoiceItem> findByOrganizationIdAndInvoiceIdInOrderByPositionAsc(UUID organizationId,
                                                                          Collection<UUID> invoiceIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from InvoiceItem it where it.organizationId = :orgId and it.invoiceId = :invoiceId")
    void deleteByInvoice(@Param("orgId") UUID organizationId, @Param("invoiceId") UUID invoiceId);
}
