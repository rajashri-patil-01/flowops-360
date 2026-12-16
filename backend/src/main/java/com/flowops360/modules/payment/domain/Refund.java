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

@Entity
@Table(name = "refunds")
public class Refund extends BaseTenantEntity {

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "return_id")
    private Long returnId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "gateway_refund_id", length = 128)
    private String gatewayRefundId;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "USD";

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private RefundStatus status = RefundStatus.PENDING_APPROVAL;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    protected Refund() {
    }

    public Refund(Long organizationId, Long paymentId, Long returnId, String idempotencyKey,
                  BigDecimal amount, String currency, String reason) {
        setOrganizationId(organizationId);
        this.paymentId = paymentId;
        this.returnId = returnId;
        this.idempotencyKey = idempotencyKey;
        this.amount = amount.setScale(2, RoundingMode.HALF_UP);
        this.currency = currency != null ? currency.toUpperCase() : "USD";
        this.reason = reason;
        this.status = RefundStatus.PENDING_APPROVAL;
    }

    public void approveAndComplete(Long approverUserId, String gatewayRefundId) {
        if (this.status != RefundStatus.PENDING_APPROVAL && this.status != RefundStatus.APPROVED) {
            throw new BusinessException("Refund is not awaiting approval/completion: " + this.status);
        }
        this.approvedBy = approverUserId;
        this.approvedAt = Instant.now();
        this.gatewayRefundId = gatewayRefundId;
        this.status = RefundStatus.COMPLETED;
    }

    public void reject(Long approverUserId, String rejectionReason) {
        if (this.status != RefundStatus.PENDING_APPROVAL) {
            throw new BusinessException("Only PENDING_APPROVAL refunds can be rejected");
        }
        this.approvedBy = approverUserId;
        this.approvedAt = Instant.now();
        this.rejectionReason = rejectionReason;
        this.status = RefundStatus.REJECTED;
    }

    public Long getPaymentId() { return paymentId; }
    public Long getReturnId() { return returnId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getGatewayRefundId() { return gatewayRefundId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getReason() { return reason; }
    public RefundStatus getStatus() { return status; }
    public Long getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public String getRejectionReason() { return rejectionReason; }
}
