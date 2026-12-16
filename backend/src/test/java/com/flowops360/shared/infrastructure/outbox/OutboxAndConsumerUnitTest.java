package com.flowops360.shared.infrastructure.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxAndConsumerUnitTest {

    @Mock private OutboxEventRepository outboxEventRepository;
    @Mock private ObjectProvider<RabbitTemplate> rabbitTemplateProvider;
    @Mock private RabbitTemplate rabbitTemplate;
    @Mock private ProcessedEventRepository processedEventRepository;
    @Mock private EventProcessingLogRepository logRepository;

    @Test
    void outboxRelayPublishesPendingEventAndMarksPublished() {
        OutboxRelay relay = new OutboxRelay(outboxEventRepository, rabbitTemplateProvider, 50, 3);
        OutboxEvent event = new OutboxEvent(
                10L, "PAYMENT", "99", "PaymentSucceeded", "payment.succeeded", "corr-1", "{\"paymentId\":99}");

        when(rabbitTemplateProvider.getIfAvailable()).thenReturn(rabbitTemplate);
        when(outboxEventRepository.findReadyForPublish(any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(event));

        int published = relay.publishPendingEvents();

        assertThat(published).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo("PUBLISHED");
        assertThat(event.getPublishedAt()).isNotNull();
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMqConfig.EVENTS_EXCHANGE), eq("payment.succeeded"),
                eq("{\"paymentId\":99}"), any(MessagePostProcessor.class));
        verify(outboxEventRepository).save(event);
    }

    @Test
    void outboxRelaySchedulesRetryAndMarksFailedAfterMaxRetries() {
        OutboxRelay relay = new OutboxRelay(outboxEventRepository, rabbitTemplateProvider, 50, 2);
        OutboxEvent event = new OutboxEvent(
                10L, "INVOICE", "42", "InvoiceGenerated", "invoice.generated", "corr-2", "{\"invoiceId\":42}");

        when(rabbitTemplateProvider.getIfAvailable()).thenReturn(rabbitTemplate);
        when(outboxEventRepository.findReadyForPublish(any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(event));
        doThrow(new AmqpException("Broker unreachable"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(MessagePostProcessor.class));

        int firstAttempt = relay.publishPendingEvents();
        assertThat(firstAttempt).isZero();
        assertThat(event.getStatus()).isEqualTo("PENDING");
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getNextRetryAt()).isNotNull();

        int secondAttempt = relay.publishPendingEvents();
        assertThat(secondAttempt).isZero();
        assertThat(event.getStatus()).isEqualTo("FAILED");
        assertThat(event.getRetryCount()).isEqualTo(2);
        assertThat(event.getNextRetryAt()).isNull();
    }

    @Test
    void financialEventConsumerProcessesOnceAndSuppressesDuplicates() {
        FinancialEventConsumer consumer = new FinancialEventConsumer(processedEventRepository, logRepository);

        MessageProperties props = new MessageProperties();
        props.setMessageId("evt-123");
        props.setHeader("eventId", "evt-123");
        props.setHeader("eventType", "PaymentSucceeded");
        props.setHeader("organizationId", 7L);
        Message msg = new Message("{\"paymentId\":1}".getBytes(StandardCharsets.UTF_8), props);

        when(processedEventRepository.existsByConsumerGroupAndEventId("financial-audit-consumer", "evt-123"))
                .thenReturn(false)
                .thenReturn(true);

        consumer.onFinancialEvent(msg);
        consumer.onFinancialEvent(msg);

        verify(processedEventRepository).saveAndFlush(any(ProcessedEvent.class));
        ArgumentCaptor<EventProcessingLog> logCaptor = ArgumentCaptor.forClass(EventProcessingLog.class);
        verify(logRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getEventId()).isEqualTo("evt-123");
        assertThat(logCaptor.getValue().getStatus()).isEqualTo("SUCCESS");

        // Second delivery never records duplicate log or ProcessedEvent
        verify(logRepository, never()).saveAll(any());
    }
}
