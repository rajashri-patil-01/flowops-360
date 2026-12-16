package com.flowops360.shared.infrastructure.outbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventProcessingLogRepository extends JpaRepository<EventProcessingLog, Long> {
    Page<EventProcessingLog> findByOrganizationIdOrderByProcessedAtDesc(Long organizationId, Pageable pageable);
}
