package com.flowops360.shared.infrastructure.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {
    boolean existsByConsumerGroupAndEventId(String consumerGroup, String eventId);
}
