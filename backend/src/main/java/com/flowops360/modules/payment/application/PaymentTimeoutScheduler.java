package com.flowops360.modules.payment.application;

import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.modules.payment.infrastructure.PaymentRepository;
import com.flowops360.shared.application.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Automatically fails stale PENDING/PROCESSING payments whose gateway timeout window elapsed.
 */
@Component
public class PaymentTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentTimeoutScheduler.class);
    private final PaymentRepository paymentRepository;

    public PaymentTimeoutScheduler(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Scheduled(fixedDelayString = "${flowops.payment.timeout-sweep-ms:60000}")
    @Transactional
    public void failTimedOutPayments() {
        List<Payment> stale = paymentRepository.findByStatusInAndExpiresAtBefore(
                List.of(PaymentStatus.PENDING, PaymentStatus.PROCESSING), Instant.now());
        for (Payment p : stale) {
            TenantContext.setContext(p.getOrganizationId(), null, false);
            try {
                p.markFailed("PAYMENT_TIMEOUT", "Payment window expired before settlement");
                paymentRepository.save(p);
                log.info("Marked timed out payment {} as FAILED", p.getId());
            } finally {
                TenantContext.clear();
            }
        }
    }
}
