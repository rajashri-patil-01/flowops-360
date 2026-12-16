package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.DemandForecast;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandForecastRepository extends JpaRepository<DemandForecast, Long> {
    List<DemandForecast> findByOrganizationIdAndModelVersionIdOrderByPeriodStartAsc(
            Long organizationId, Long modelVersionId);
    List<DemandForecast> findByOrganizationIdOrderByPeriodStartAsc(Long organizationId);
}
