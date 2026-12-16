package com.flowops360.modules.tenant.infrastructure;

import com.flowops360.modules.tenant.domain.SubscriptionStatus;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TenantSubscriptionRepository extends JpaRepository<TenantSubscription, Long> {

    Optional<TenantSubscription> findTopByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId);

    List<TenantSubscription> findByStatusInAndCurrentPeriodEndBefore(List<SubscriptionStatus> statuses, Instant now);
}
