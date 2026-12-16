package com.flowops360.shared.infrastructure.observability;

import com.flowops360.shared.infrastructure.outbox.OutboxEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Custom Prometheus/Micrometer business and reliability metrics for FlowOps 360.
 */
@Component
public class FlowOpsMetrics {

    private final Counter ordersCreated;
    private final Counter paymentsSucceeded;
    private final Counter paymentsFailed;
    private final Counter rateLimitBlocked;
    private final Counter loginLocked;

    public FlowOpsMetrics(MeterRegistry registry, OutboxEventRepository outboxRepository) {
        this.ordersCreated = Counter.builder("flowops.orders.created.total")
                .description("Total orders created")
                .register(registry);
        this.paymentsSucceeded = Counter.builder("flowops.payments.succeeded.total")
                .description("Total captured payments")
                .register(registry);
        this.paymentsFailed = Counter.builder("flowops.payments.failed.total")
                .description("Total failed payment attempts")
                .register(registry);
        this.rateLimitBlocked = Counter.builder("flowops.security.ratelimit.blocked.total")
                .description("Total HTTP requests rejected by rate limiter")
                .register(registry);
        this.loginLocked = Counter.builder("flowops.security.login.locked.total")
                .description("Total account lockout events")
                .register(registry);

        Gauge.builder("flowops.outbox.total.count", outboxRepository, repo -> (double) repo.count())
                .description("Total rows in outbox_events")
                .register(registry);
    }

    public void recordOrderCreated() { ordersCreated.increment(); }
    public void recordPaymentSucceeded() { paymentsSucceeded.increment(); }
    public void recordPaymentFailed() { paymentsFailed.increment(); }
    public void recordRateLimitBlocked() { rateLimitBlocked.increment(); }
    public void recordLoginLocked() { loginLocked.increment(); }
}
