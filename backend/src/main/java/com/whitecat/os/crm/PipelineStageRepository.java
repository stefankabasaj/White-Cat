package com.whitecat.os.crm;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PipelineStageRepository extends JpaRepository<PipelineStage, UUID> {

    List<PipelineStage> findByOrganizationIdOrderByPositionAsc(UUID organizationId);

    List<PipelineStage> findByOrganizationIdAndKind(UUID organizationId, StageKind kind);

    Optional<PipelineStage> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
