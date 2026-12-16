package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.AnalyticsJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalyticsJobRepository extends JpaRepository<AnalyticsJob, Long> {
    Page<AnalyticsJob> findByOrganizationIdOrderByStartedAtDescIdDesc(Long organizationId, Pageable pageable);
}
