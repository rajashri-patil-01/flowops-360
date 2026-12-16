package com.flowops360.modules.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "payment_webhooks")
public class PaymentWebhook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "provider", nullable = false, length = 48)
    private String provider;

    @Column(name = "external_event_id", nullable = false, length = 128)
    private String externalEventId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "signature_header", length = 255)
    private String signatureHeader;

    @Column(name = "signature_valid", nullable = false)
    private boolean signatureValid;

    @Column(name = "payload_json", nullable = false, columnDefinition = "json")
    private String payloadJson;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "RECEIVED";

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PaymentWebhook() {
    }

    public PaymentWebhook(Long organizationId, Long paymentId, String provider, String externalEventId,
                          String eventType, String signatureHeader, boolean signatureValid, String payloadJson) {
        this.organizationId = organizationId;
        this.paymentId = paymentId;
        this.provider = provider;
        this.externalEventId = externalEventId;
        this.eventType = eventType;
        this.signatureHeader = signatureHeader;
        this.signatureValid = signatureValid;
        this.payloadJson = payloadJson;
        this.status = signatureValid ? "RECEIVED" : "INVALID_SIGNATURE";
        this.createdAt = Instant.now();
    }

    public void markProcessed(Long orgId, Long paymentId) {
        this.organizationId = orgId;
        this.paymentId = paymentId;
        this.status = "PROCESSED";
        this.processedAt = Instant.now();
    }

    public void markFailed(String error) {
        this.status = "FAILED";
        this.retryCount += 1;
        this.errorMessage = error;
    }

    public Long getId() { return id; }
    public String getProvider() { return provider; }
    public String getExternalEventId() { return externalEventId; }
    public String getEventType() { return eventType; }
    public boolean isSignatureValid() { return signatureValid; }
    public String getStatus() { return status; }
    public Instant getProcessedAt() { return processedAt; }
}
