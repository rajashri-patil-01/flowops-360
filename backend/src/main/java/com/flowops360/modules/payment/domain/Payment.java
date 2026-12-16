package com.flowops360.modules.payment.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import com.flowops360.shared.exception.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Payment aggregate. Never stores raw card PAN/CVV—only masked token metadata and gateway references.
 */
@Entity
@Table(name = "payments")
public class Payment extends BaseTenantEntity {

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "gateway_provider", nullable = false, length = 48)
    private String gatewayProvider = "SANDBOX";

    @Column(name = "gateway_txn_id", length = 128)
    private String gatewayTxnId;

    @Column(name = "payment_method_type", nullable = false, length = 48)
    private String paymentMethodType;

    @Column(name = "payment_token_masked", length = 64)
    private String paymentTokenMasked;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "requested_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal requestedAmount = BigDecimal.ZERO;

    @Column(name = "authorized_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal authorizedAmount = BigDecimal.ZERO;

    @Column(name = "captured_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal capturedAmount = BigDecimal.ZERO;

    @Column(name = "refunded_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(name = "failure_code", length = 64)
    private String failureCode;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected Payment() {
    }

    public Payment(Long organizationId, Long orderId, String idempotencyKey, String gatewayProvider,
                   String paymentMethodType, String paymentTokenMasked, String currency,
                   BigDecimal requestedAmount, Instant expiresAt) {
        setOrganizationId(organizationId);
        this.orderId = orderId;
        this.idempotencyKey = idempotencyKey;
        this.gatewayProvider = gatewayProvider != null ? gatewayProvider : "SANDBOX";
        this.paymentMethodType = paymentMethodType;
        this.paymentTokenMasked = paymentTokenMasked;
        this.currency = currency != null ? currency.toUpperCase() : "INR";
        this.requestedAmount = requestedAmount.setScale(2, RoundingMode.HALF_UP);
        this.status = PaymentStatus.PENDING;
        this.expiresAt = expiresAt;
    }

    public void markProcessing(String gatewayTxnId) {
        this.status = PaymentStatus.PROCESSING;
        this.gatewayTxnId = gatewayTxnId;
        this.failureCode = null;
        this.failureReason = null;
    }

    public void markSuccess(String gatewayTxnId, BigDecimal capturedAmount) {
        this.status = PaymentStatus.SUCCESS;
        this.gatewayTxnId = gatewayTxnId;
        BigDecimal scaled = capturedAmount.setScale(2, RoundingMode.HALF_UP);
        this.authorizedAmount = scaled;
        this.capturedAmount = scaled;
        this.failureCode = null;
        this.failureReason = null;
        this.expiresAt = null;
    }

    public void markFailed(String failureCode, String failureReason) {
        if (this.status == PaymentStatus.SUCCESS || this.status == PaymentStatus.REFUNDED
                || this.status == PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BusinessException("Cannot mark a settled payment as FAILED");
        }
        this.status = PaymentStatus.FAILED;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
    }

    public void markCancelled(String reason) {
        if (this.status != PaymentStatus.PENDING && this.status != PaymentStatus.PROCESSING
                && this.status != PaymentStatus.FAILED) {
            throw new BusinessException("Only PENDING, PROCESSING or FAILED payments can be cancelled");
        }
        this.status = PaymentStatus.CANCELLED;
        this.failureReason = reason;
    }

    public void applyRefund(BigDecimal refundAmount) {
        if (this.status != PaymentStatus.SUCCESS && this.status != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BusinessException("Refunds are only allowed on successful payments");
        }
        BigDecimal scaled = refundAmount.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Refund amount must be positive");
        }
        BigDecimal nextRefunded = this.refundedAmount.add(scaled);
        if (nextRefunded.compareTo(this.capturedAmount) > 0) {
            throw new BusinessException("Refund exceeds remaining refundable balance (captured="
                    + capturedAmount + ", alreadyRefunded=" + refundedAmount + ", requested=" + scaled + ")");
        }
        this.refundedAmount = nextRefunded;
        this.status = nextRefunded.compareTo(this.capturedAmount) == 0
                ? PaymentStatus.REFUNDED
                : PaymentStatus.PARTIALLY_REFUNDED;
    }

    public BigDecimal getRemainingRefundableAmount() {
        return capturedAmount.subtract(refundedAmount).max(BigDecimal.ZERO);
    }

    public Long getOrderId() { return orderId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getGatewayProvider() { return gatewayProvider; }
    public String getGatewayTxnId() { return gatewayTxnId; }
    public String getPaymentMethodType() { return paymentMethodType; }
    public String getPaymentTokenMasked() { return paymentTokenMasked; }
    public String getCurrency() { return currency; }
    public BigDecimal getRequestedAmount() { return requestedAmount; }
    public BigDecimal getAuthorizedAmount() { return authorizedAmount; }
    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public PaymentStatus getStatus() { return status; }
    public String getFailureCode() { return failureCode; }
    public String getFailureReason() { return failureReason; }
    public Instant getExpiresAt() { return expiresAt; }
}
