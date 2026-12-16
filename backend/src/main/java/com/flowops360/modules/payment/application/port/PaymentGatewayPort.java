package com.flowops360.modules.payment.application.port;

import java.math.BigDecimal;

/**
 * Payment provider abstraction (Dependency Inversion) decoupling core business logic
 * from Sandbox or production PSP adapters (Stripe/Razorpay/Adyen).
 */
public interface PaymentGatewayPort {

    String providerName();

    GatewayChargeResult initiateCharge(GatewayChargeRequest request);

    GatewayRefundResult initiateRefund(GatewayRefundRequest request);

    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);

    record GatewayChargeRequest(
            Long organizationId,
            Long paymentId,
            String idempotencyKey,
            String paymentMethodType,
            String paymentToken,
            BigDecimal amount,
            String currency
    ) {
    }

    record GatewayChargeResult(
            boolean immediateSuccess,
            boolean pendingAsync,
            String gatewayTxnId,
            String failureCode,
            String failureReason
    ) {
    }

    record GatewayRefundRequest(
            Long organizationId,
            String gatewayTxnId,
            String idempotencyKey,
            BigDecimal amount,
            String currency,
            String reason
    ) {
    }

    record GatewayRefundResult(
            boolean success,
            String gatewayRefundId,
            String failureCode,
            String failureReason
    ) {
    }
}
