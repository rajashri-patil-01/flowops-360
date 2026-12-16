package com.flowops360.modules.tenant.infrastructure;

import com.flowops360.modules.tenant.domain.SubscriptionPlan;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    @EntityGraph(attributePaths = "features")
    List<SubscriptionPlan> findByActiveTrueOrderByMonthlyPriceAsc();

    @EntityGraph(attributePaths = "features")
    Optional<SubscriptionPlan> findWithFeaturesByCodeIgnoreCase(String code);

    @EntityGraph(attributePaths = "features")
    Optional<SubscriptionPlan> findWithFeaturesById(Long id);
}
