package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.ForecastModelVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ForecastModelVersionRepository extends JpaRepository<ForecastModelVersion, Long> {
    Optional<ForecastModelVersion> findTopByOrganizationIdAndProductIdOrderByCreatedAtDescIdDesc(
            Long organizationId, Long productId);
    List<ForecastModelVersion> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId);
}
