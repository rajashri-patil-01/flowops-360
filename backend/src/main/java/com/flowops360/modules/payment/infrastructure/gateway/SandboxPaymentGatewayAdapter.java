package com.flowops360.modules.payment.infrastructure.gateway;

import com.flowops360.modules.payment.application.port.PaymentGatewayPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Deterministic Sandbox Payment Provider for development and automated testing.
 * Token conventions:
 * - "tok_fail*" -> simulated card/payment decline
 * - "tok_async*" -> simulated asynchronous PROCESSING awaiting webhook completion
 * - any other valid non-PAN token -> immediate SUCCESS capture
 */
@Component
public class SandboxPaymentGatewayAdapter implements PaymentGatewayPort {

    private final String webhookSecret;

    public SandboxPaymentGatewayAdapter(@Value("${flowops.payment.webhook-secret}") String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    @Override
    public String providerName() {
        return "SANDBOX";
    }

    @Override
    public GatewayChargeResult initiateCharge(GatewayChargeRequest request) {
        String token = request.paymentToken() != null ? request.paymentToken().trim().toLowerCase() : "";
        String txnId = "SBX-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();

        if (token.startsWith("tok_fail")) {
            return new GatewayChargeResult(false, false, txnId, "CARD_DECLINED",
                    "Sandbox gateway declined payment token");
        }
        if (token.startsWith("tok_async") || token.startsWith("tok_pending")) {
            return new GatewayChargeResult(false, true, txnId, null, null);
        }
        return new GatewayChargeResult(true, false, txnId, null, null);
    }

    @Override
    public GatewayRefundResult initiateRefund(GatewayRefundRequest request) {
        String refundId = "SBX-RF-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        return new GatewayRefundResult(true, refundId, null, null);
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        if (rawPayload == null || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String provided = signatureHeader.startsWith("sha256=")
                ? signatureHeader.substring(7).trim()
                : signatureHeader.trim();
        String expected = computeHmacSha256(rawPayload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    public String computeHmacSha256(String rawPayload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to verify HMAC-SHA256 webhook signature", e);
        }
    }
}
