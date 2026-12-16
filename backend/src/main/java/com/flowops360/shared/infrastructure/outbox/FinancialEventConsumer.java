package com.flowops360.shared.infrastructure.outbox;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/**
 * Idempotent RabbitMQ consumer for financial domain events (PaymentSucceeded, PaymentFailed,
 * RefundCompleted, InvoiceGenerated, ReconciliationCompleted).
 */
@Component
@Profile("!test")
public class FinancialEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(FinancialEventConsumer.class);
    private static final String CONSUMER_GROUP = "financial-audit-consumer";

    private final ProcessedEventRepository processedEventRepository;
    private final EventProcessingLogRepository logRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public FinancialEventConsumer(
            ProcessedEventRepository processedEventRepository,
            EventProcessingLogRepository logRepository
    ) {
        this.processedEventRepository = processedEventRepository;
        this.logRepository = logRepository;
    }

    @RabbitListener(queues = RabbitMqConfig.FINANCIAL_QUEUE)
    @Transactional
    public void onFinancialEvent(Message message) {
        long startNs = System.nanoTime();
        String eventId = headerAsString(message, "eventId", message.getMessageProperties().getMessageId());
        String eventType = headerAsString(message, "eventType", "UNKNOWN");
        Long orgId = headerAsLong(message, "organizationId");
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);

        if (eventId != null && processedEventRepository.existsByConsumerGroupAndEventId(CONSUMER_GROUP, eventId)) {
            log.debug("Ignoring duplicate event {} in {}", eventId, CONSUMER_GROUP);
            return;
        }

        validatePayloadTenantConsistency(orgId, payload);
        if (orgId != null) {
            TenantContext.setContext(orgId, null, false);
        }
        try {
            if (eventId != null) {
                processedEventRepository.saveAndFlush(new ProcessedEvent(CONSUMER_GROUP, eventId));
            }
            log.info("Processed financial domain event type={} id={} org={} payload={}",
                    eventType, eventId, orgId, payload);
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            logRepository.save(new EventProcessingLog(
                    eventId != null ? eventId : "unknown", orgId, eventType, CONSUMER_GROUP,
                    "SUCCESS", 1, null, durationMs));
        } catch (DataIntegrityViolationException dup) {
            log.debug("Concurrent duplicate event {} ignored cleanly", eventId);
        } catch (Exception ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            logRepository.save(new EventProcessingLog(
                    eventId != null ? eventId : "unknown", orgId, eventType, CONSUMER_GROUP,
                    "FAILED", 1, ex.getMessage(), durationMs));
            throw ex;
        } finally {
            TenantContext.clear();
        }
    }

    private void validatePayloadTenantConsistency(Long headerOrgId, String payload) {
        if (headerOrgId == null || payload == null || payload.isBlank()) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode payloadOrg = root.get("organizationId");
            if (payloadOrg != null && payloadOrg.isNumber() && payloadOrg.asLong() != headerOrgId) {
                throw new TenantAccessDeniedException(
                        "Cross-tenant message mismatch: header org=" + headerOrgId + " payload org=" + payloadOrg.asLong());
            }
        } catch (TenantAccessDeniedException ex) {
            throw ex;
        } catch (Exception ignored) {
            // Non-JSON payload handled safely without breaking audit log
        }
    }

    private String headerAsString(Message message, String key, String fallback) {
        Object val = message.getMessageProperties().getHeaders().get(key);
        return val != null ? String.valueOf(val) : fallback;
    }

    private Long headerAsLong(Message message, String key) {
        Object val = message.getMessageProperties().getHeaders().get(key);
        if (val instanceof Number n) {
            return n.longValue();
        }
        return val != null ? Long.parseLong(String.valueOf(val)) : null;
    }
}
