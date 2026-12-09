package com.whitecat.os.finance;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpenseRepository extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {

    Optional<Expense> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Modifying
    @Query("delete from Expense e where e.organizationId = :orgId and e.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
