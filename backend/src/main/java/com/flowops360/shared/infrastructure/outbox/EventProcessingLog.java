package com.flowops360.shared.infrastructure.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "event_processing_logs")
public class EventProcessingLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 64)
    private String eventId;

    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "consumer_group", nullable = false, length = 80)
    private String consumerGroup;

    @Column(name = "status", nullable = false, length = 24)
    private String status;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt = Instant.now();

    protected EventProcessingLog() {
    }

    public EventProcessingLog(String eventId, Long organizationId, String eventType, String consumerGroup,
                              String status, int attemptNumber, String errorMessage, Long durationMs) {
        this.eventId = eventId;
        this.organizationId = organizationId;
        this.eventType = eventType;
        this.consumerGroup = consumerGroup;
        this.status = status;
        this.attemptNumber = attemptNumber;
        this.errorMessage = errorMessage;
        this.durationMs = durationMs;
        this.processedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public Long getOrganizationId() { return organizationId; }
    public String getEventType() { return eventType; }
    public String getConsumerGroup() { return consumerGroup; }
    public String getStatus() { return status; }
    public int getAttemptNumber() { return attemptNumber; }
    public String getErrorMessage() { return errorMessage; }
    public Long getDurationMs() { return durationMs; }
    public Instant getProcessedAt() { return processedAt; }
}
