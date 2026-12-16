package com.flowops360.shared.infrastructure.outbox;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")
public class RabbitMqConfig {

    public static final String EVENTS_EXCHANGE = "flowops.events";
    public static final String DLX_EXCHANGE = "flowops.dlx";
    public static final String DLQ_QUEUE = "flowops.dlq";
    public static final String FINANCIAL_QUEUE = "flowops.financial.queue";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DLQ_QUEUE).build();
    }

    @Bean
    public Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with("dlq");
    }

    @Bean
    public Queue financialQueue() {
        return QueueBuilder.durable(FINANCIAL_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "dlq")
                .build();
    }

    @Bean
    public Binding paymentEventsBinding(Queue financialQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(financialQueue).to(eventsExchange).with("payment.#");
    }

    @Bean
    public Binding refundEventsBinding(Queue financialQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(financialQueue).to(eventsExchange).with("refund.#");
    }

    @Bean
    public Binding invoiceEventsBinding(Queue financialQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(financialQueue).to(eventsExchange).with("invoice.#");
    }

    @Bean
    public Binding reconciliationEventsBinding(Queue financialQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(financialQueue).to(eventsExchange).with("reconciliation.#");
    }
}
