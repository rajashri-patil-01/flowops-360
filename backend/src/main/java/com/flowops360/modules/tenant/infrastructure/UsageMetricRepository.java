package com.flowops360.modules.tenant.infrastructure;

import com.flowops360.modules.tenant.domain.UsageMetric;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsageMetricRepository extends JpaRepository<UsageMetric, Long> {
    Optional<UsageMetric> findByOrganizationIdAndPeriodYm(Long organizationId, String periodYm);
}
