package com.whitecat.os.ai;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiRequestRepository extends JpaRepository<AiRequest, UUID> {

    Page<AiRequest> findByOrganizationId(UUID organizationId, Pageable pageable);

    Optional<AiRequest> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
