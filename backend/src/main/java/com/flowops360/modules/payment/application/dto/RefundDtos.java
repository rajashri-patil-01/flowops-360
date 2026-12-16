package com.flowops360.modules.payment.application.dto;

import com.flowops360.modules.payment.domain.Refund;
import com.flowops360.modules.payment.domain.RefundStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class RefundDtos {

    private RefundDtos() {
    }

    public record CreateRefundRequest(
            @NotNull Long paymentId,
            Long returnId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 255) String reason,
            boolean autoApprove
    ) {
    }

    public record RejectRefundRequest(
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record RefundResponse(
            Long id,
            Long organizationId,
            Long paymentId,
            Long returnId,
            String idempotencyKey,
            String gatewayRefundId,
            BigDecimal amount,
            String currency,
            String reason,
            RefundStatus status,
            Long approvedBy,
            Instant approvedAt,
            String rejectionReason,
            Instant createdAt
    ) {
        public static RefundResponse from(Refund r) {
            return new RefundResponse(
                    r.getId(),
                    r.getOrganizationId(),
                    r.getPaymentId(),
                    r.getReturnId(),
                    r.getIdempotencyKey(),
                    r.getGatewayRefundId(),
                    r.getAmount(),
                    r.getCurrency(),
                    r.getReason(),
                    r.getStatus(),
                    r.getApprovedBy(),
                    r.getApprovedAt(),
                    r.getRejectionReason(),
                    r.getCreatedAt()
            );
        }
    }
}
