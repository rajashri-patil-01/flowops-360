package com.flowops360.modules.payment.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.payment.application.dto.PaymentDtos.WebhookAckResponse;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort;
import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentWebhook;
import com.flowops360.modules.payment.infrastructure.PaymentRepository;
import com.flowops360.modules.payment.infrastructure.PaymentWebhookRepository;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Verifies payment gateway webhook signatures on the backend and enforces strict duplicate-event protection.
 */
@Service
public class PaymentWebhookService {

    private final PaymentGatewayPort paymentGateway;
    private final PaymentWebhookRepository webhookRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    public PaymentWebhookService(
            PaymentGatewayPort paymentGateway,
            PaymentWebhookRepository webhookRepository,
            PaymentRepository paymentRepository,
            PaymentService paymentService,
            ObjectMapper objectMapper
    ) {
        this.paymentGateway = paymentGateway;
        this.webhookRepository = webhookRepository;
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public WebhookAckResponse processWebhook(String provider, String signatureHeader, String rawPayload) {
        String normalizedProvider = provider.trim().toUpperCase();
        boolean validSignature = paymentGateway.verifyWebhookSignature(rawPayload, signatureHeader);

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.MALFORMED_REQUEST, "Invalid webhook JSON payload");
        }

        String externalEventId = root.path("eventId").asText("");
        String eventType = root.path("eventType").asText("UNKNOWN");
        String gatewayTxnId = root.path("gatewayTxnId").asText("");
        if (externalEventId.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Webhook eventId is required");
        }

        if (!validSignature) {
            // Log tampered/unverified webhook attempts without modifying payment state.
            webhookRepository.findByProviderAndExternalEventId(normalizedProvider, externalEventId)
                    .orElseGet(() -> webhookRepository.save(new PaymentWebhook(
                            null, null, normalizedProvider, externalEventId,
                            eventType, signatureHeader, false, rawPayload)));
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid webhook signature");
        }

        Optional<PaymentWebhook> existing = webhookRepository
                .findByProviderAndExternalEventId(normalizedProvider, externalEventId);
        if (existing.isPresent()) {
            return new WebhookAckResponse(normalizedProvider, externalEventId, true, existing.get().getStatus());
        }

        PaymentWebhook record = new PaymentWebhook(
                null, null, normalizedProvider, externalEventId,
                eventType, signatureHeader, true, rawPayload);
        try {
            record = webhookRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException dup) {
            return new WebhookAckResponse(normalizedProvider, externalEventId, true, "PROCESSED");
        }

        Optional<Payment> paymentOpt = gatewayTxnId.isBlank()
                ? Optional.empty()
                : paymentRepository.findByGatewayTxnId(gatewayTxnId);

        if (paymentOpt.isPresent()) {
            Payment payment = paymentOpt.get();
            boolean succeeded = "PAYMENT_SUCCEEDED".equalsIgnoreCase(eventType);
            boolean failed = "PAYMENT_FAILED".equalsIgnoreCase(eventType);
            if (succeeded || failed) {
                paymentService.handleWebhookOutcome(
                        payment.getOrganizationId(),
                        payment,
                        succeeded,
                        gatewayTxnId,
                        root.path("failureCode").asText(null),
                        root.path("failureReason").asText(null)
                );
            }
            record.markProcessed(payment.getOrganizationId(), payment.getId());
        } else {
            record.markProcessed(null, null);
        }
        webhookRepository.save(record);

        return new WebhookAckResponse(normalizedProvider, externalEventId, false, record.getStatus());
    }
}
