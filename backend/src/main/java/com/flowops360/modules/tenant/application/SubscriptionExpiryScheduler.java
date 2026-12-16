package com.flowops360.modules.tenant.application;

import com.flowops360.modules.tenant.domain.SubscriptionStatus;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import com.flowops360.modules.tenant.infrastructure.TenantSubscriptionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class SubscriptionExpiryScheduler {

    private final TenantSubscriptionRepository subscriptionRepository;

    public SubscriptionExpiryScheduler(TenantSubscriptionRepository subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    @Scheduled(fixedDelayString = "${flowops.saas.expiry-sweep-ms:300000}")
    @Transactional
    public int expireElapsedSubscriptions() {
        List<TenantSubscription> expired = subscriptionRepository.findByStatusInAndCurrentPeriodEndBefore(
                List.of(SubscriptionStatus.TRIALING, SubscriptionStatus.ACTIVE), Instant.now());
        for (TenantSubscription sub : expired) {
            sub.markExpired();
            subscriptionRepository.save(sub);
        }
        return expired.size();
    }
}
