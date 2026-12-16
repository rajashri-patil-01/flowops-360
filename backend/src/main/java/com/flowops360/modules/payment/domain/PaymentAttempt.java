package com.flowops360.modules.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "payment_attempts")
public class PaymentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Column(name = "gateway_provider", nullable = false, length = 48)
    private String gatewayProvider;

    @Column(name = "gateway_reference", length = 128)
    private String gatewayReference;

    @Column(name = "payment_method_type", nullable = false, length = 48)
    private String paymentMethodType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PaymentStatus status;

    @Column(name = "failure_code", length = 64)
    private String failureCode;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PaymentAttempt() {
    }

    public PaymentAttempt(Long organizationId, Long paymentId, int attemptNumber, String gatewayProvider,
                          String paymentMethodType, PaymentStatus status, Instant expiresAt) {
        this.organizationId = organizationId;
        this.paymentId = paymentId;
        this.attemptNumber = attemptNumber;
        this.gatewayProvider = gatewayProvider;
        this.paymentMethodType = paymentMethodType;
        this.status = status;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public void markResult(PaymentStatus status, String gatewayReference, String failureCode, String failureReason) {
        this.status = status;
        this.gatewayReference = gatewayReference;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        if (status == PaymentStatus.SUCCESS || status == PaymentStatus.FAILED || status == PaymentStatus.CANCELLED) {
            this.completedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public int getAttemptNumber() { return attemptNumber; }
    public String getGatewayProvider() { return gatewayProvider; }
    public String getGatewayReference() { return gatewayReference; }
    public PaymentStatus getStatus() { return status; }
    public String getFailureCode() { return failureCode; }
    public String getFailureReason() { return failureReason; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
