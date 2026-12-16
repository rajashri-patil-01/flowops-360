package com.flowops360.shared.infrastructure.outbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findByOrganizationIdAndAggregateTypeAndAggregateIdOrderByCreatedAtDesc(
            Long organizationId, String aggregateType, String aggregateId);

    @Query("""
            SELECT e FROM OutboxEvent e
            WHERE e.status = 'PENDING'
              AND (e.nextRetryAt IS NULL OR e.nextRetryAt <= :now)
            ORDER BY e.createdAt ASC, e.id ASC
            """)
    List<OutboxEvent> findReadyForPublish(@Param("now") Instant now, Pageable pageable);

    Optional<OutboxEvent> findByIdAndOrganizationId(Long id, Long organizationId);

    Page<OutboxEvent> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);
}
