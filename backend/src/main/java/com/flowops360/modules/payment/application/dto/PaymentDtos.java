package com.flowops360.modules.payment.application.dto;

import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentAttempt;
import com.flowops360.modules.payment.domain.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record InitiatePaymentRequest(
            @NotNull Long orderId,
            @NotBlank @Size(max = 48) String paymentMethodType,
            @NotBlank
            @Size(min = 4, max = 128)
            @Pattern(regexp = "^(?!\\d{13,19}$).*$", message = "Raw card numbers (PAN) are prohibited; supply a gateway token")
            String paymentToken,
            @Size(max = 48) String gatewayProvider
    ) {
    }

    public record RetryPaymentRequest(
            @NotBlank
            @Size(min = 4, max = 128)
            @Pattern(regexp = "^(?!\\d{13,19}$).*$", message = "Raw card numbers (PAN) are prohibited; supply a gateway token")
            String paymentToken
    ) {
    }

    public record PaymentAttemptResponse(
            Long id,
            int attemptNumber,
            String gatewayProvider,
            String gatewayReference,
            PaymentStatus status,
            String failureCode,
            String failureReason,
            Instant expiresAt,
            Instant completedAt,
            Instant createdAt
    ) {
        public static PaymentAttemptResponse from(PaymentAttempt a) {
            return new PaymentAttemptResponse(
                    a.getId(),
                    a.getAttemptNumber(),
                    a.getGatewayProvider(),
                    a.getGatewayReference(),
                    a.getStatus(),
                    a.getFailureCode(),
                    a.getFailureReason(),
                    a.getExpiresAt(),
                    a.getCompletedAt(),
                    a.getCreatedAt()
            );
        }
    }

    public record PaymentResponse(
            Long id,
            Long organizationId,
            Long orderId,
            String idempotencyKey,
            String gatewayProvider,
            String gatewayTxnId,
            String paymentMethodType,
            String paymentTokenMasked,
            String currency,
            BigDecimal requestedAmount,
            BigDecimal authorizedAmount,
            BigDecimal capturedAmount,
            BigDecimal refundedAmount,
            BigDecimal remainingRefundableAmount,
            PaymentStatus status,
            String failureCode,
            String failureReason,
            Instant expiresAt,
            Instant createdAt,
            List<PaymentAttemptResponse> attempts
    ) {
        public static PaymentResponse from(Payment p, List<PaymentAttempt> attempts) {
            return new PaymentResponse(
                    p.getId(),
                    p.getOrganizationId(),
                    p.getOrderId(),
                    p.getIdempotencyKey(),
                    p.getGatewayProvider(),
                    p.getGatewayTxnId(),
                    p.getPaymentMethodType(),
                    p.getPaymentTokenMasked(),
                    p.getCurrency(),
                    p.getRequestedAmount(),
                    p.getAuthorizedAmount(),
                    p.getCapturedAmount(),
                    p.getRefundedAmount(),
                    p.getRemainingRefundableAmount(),
                    p.getStatus(),
                    p.getFailureCode(),
                    p.getFailureReason(),
                    p.getExpiresAt(),
                    p.getCreatedAt(),
                    attempts != null ? attempts.stream().map(PaymentAttemptResponse::from).toList() : List.of()
            );
        }
    }

    public record WebhookAckResponse(
            String provider,
            String externalEventId,
            boolean duplicate,
            String status
    ) {
    }
}
