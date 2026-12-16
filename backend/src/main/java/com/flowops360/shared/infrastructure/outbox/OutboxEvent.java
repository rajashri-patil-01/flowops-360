package com.flowops360.shared.infrastructure.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "aggregate_type", nullable = false, length = 64)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 64)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "event_version", nullable = false)
    private int eventVersion = 1;

    @Column(name = "routing_key", nullable = false, length = 100)
    private String routingKey;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "payload_json", nullable = false, columnDefinition = "json")
    private String payloadJson;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "PENDING";

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected OutboxEvent() {
    }

    public OutboxEvent(Long organizationId, String aggregateType, String aggregateId, String eventType,
                       String routingKey, String correlationId, String payloadJson) {
        this.eventId = UUID.randomUUID().toString();
        this.organizationId = organizationId;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.routingKey = routingKey;
        this.correlationId = correlationId;
        this.payloadJson = payloadJson;
        this.status = "PENDING";
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        this.status = "PUBLISHED";
        this.publishedAt = Instant.now();
        this.lastError = null;
        this.nextRetryAt = null;
    }

    public void markRetryOrFailed(String error, int maxRetries) {
        this.retryCount += 1;
        this.lastError = error != null && error.length() > 490 ? error.substring(0, 490) : error;
        if (this.retryCount >= maxRetries) {
            this.status = "FAILED";
            this.nextRetryAt = null;
        } else {
            this.status = "PENDING";
            long backoffSeconds = Math.min(300L, (long) Math.pow(2, this.retryCount) * 5L);
            this.nextRetryAt = Instant.now().plusSeconds(backoffSeconds);
        }
    }

    public void resetForManualRetry() {
        this.status = "PENDING";
        this.nextRetryAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public Long getOrganizationId() { return organizationId; }
    public String getAggregateType() { return aggregateType; }
    public String getAggregateId() { return aggregateId; }
    public String getEventType() { return eventType; }
    public int getEventVersion() { return eventVersion; }
    public String getRoutingKey() { return routingKey; }
    public String getCorrelationId() { return correlationId; }
    public String getPayloadJson() { return payloadJson; }
    public String getStatus() { return status; }
    public int getRetryCount() { return retryCount; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public String getLastError() { return lastError; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
