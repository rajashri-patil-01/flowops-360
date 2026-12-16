package com.flowops360.shared.infrastructure.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Polls pending outbox events and publishes them reliably to RabbitMQ with exponential retry backoff.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outboxRepository;
    private final ObjectProvider<RabbitTemplate> rabbitTemplateProvider;
    private final int batchSize;
    private final int maxRetries;

    public OutboxRelay(
            OutboxEventRepository outboxRepository,
            ObjectProvider<RabbitTemplate> rabbitTemplateProvider,
            @Value("${flowops.outbox.batch-size:50}") int batchSize,
            @Value("${flowops.outbox.max-retries:5}") int maxRetries
    ) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplateProvider = rabbitTemplateProvider;
        this.batchSize = batchSize;
        this.maxRetries = maxRetries;
    }

    @Scheduled(fixedDelayString = "${flowops.outbox.poll-interval-ms:2000}")
    @Transactional
    public int publishPendingEvents() {
        RabbitTemplate rabbitTemplate = rabbitTemplateProvider.getIfAvailable();
        if (rabbitTemplate == null) {
            return 0;
        }

        List<OutboxEvent> pending = outboxRepository.findReadyForPublish(
                Instant.now(), PageRequest.of(0, batchSize));
        int publishedCount = 0;

        for (OutboxEvent event : pending) {
            try {
                MessagePostProcessor headers = msg -> {
                    msg.getMessageProperties().setMessageId(event.getEventId());
                    msg.getMessageProperties().setHeader("eventId", event.getEventId());
                    msg.getMessageProperties().setHeader("eventType", event.getEventType());
                    msg.getMessageProperties().setHeader("eventVersion", event.getEventVersion());
                    msg.getMessageProperties().setHeader("organizationId", event.getOrganizationId());
                    msg.getMessageProperties().setHeader("correlationId", event.getCorrelationId());
                    return msg;
                };
                rabbitTemplate.convertAndSend(
                        RabbitMqConfig.EVENTS_EXCHANGE, event.getRoutingKey(), event.getPayloadJson(), headers);
                event.markPublished();
                publishedCount++;
            } catch (Exception ex) {
                log.warn("Outbox publish failed for event {}: {}", event.getEventId(), ex.getMessage());
                event.markRetryOrFailed(ex.getMessage(), maxRetries);
            }
            outboxRepository.save(event);
        }
        return publishedCount;
    }
}
