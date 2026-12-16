package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.AnomalyRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AnomalyRecordRepository extends JpaRepository<AnomalyRecord, Long> {
    Page<AnomalyRecord> findByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId, Pageable pageable);
    Page<AnomalyRecord> findByOrganizationIdAndStatusOrderByCreatedAtDescIdDesc(
            Long organizationId, String status, Pageable pageable);
    Optional<AnomalyRecord> findByIdAndOrganizationId(Long id, Long organizationId);
}
