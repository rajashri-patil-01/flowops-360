package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.ReportExport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportExportRepository extends JpaRepository<ReportExport, Long> {
    Page<ReportExport> findByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId, Pageable pageable);
}
