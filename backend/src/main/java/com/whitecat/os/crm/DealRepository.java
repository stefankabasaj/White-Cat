package com.whitecat.os.crm;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DealRepository extends JpaRepository<Deal, UUID>, JpaSpecificationExecutor<Deal> {

    Optional<Deal> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Deal d where d.id = :id and d.organizationId = :orgId")
    Optional<Deal> findForUpdate(@Param("id") UUID id, @Param("orgId") UUID organizationId);

    List<Deal> findByOrganizationIdAndStageId(UUID organizationId, UUID stageId, Pageable pageable);

    @Query("""
            select new com.whitecat.os.crm.StageTotals(d.stageId, count(d), sum(d.amount))
            from Deal d where d.organizationId = :orgId group by d.stageId
            """)
    List<StageTotals> totalsByStage(@Param("orgId") UUID organizationId);

    @Modifying
    @Query("delete from Deal d where d.organizationId = :orgId and d.demo = true")
    int deleteDemo(@Param("orgId") UUID organizationId);
}
