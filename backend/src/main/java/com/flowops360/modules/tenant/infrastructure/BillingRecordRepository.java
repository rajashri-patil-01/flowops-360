package com.flowops360.modules.tenant.infrastructure;

import com.flowops360.modules.tenant.domain.BillingRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingRecordRepository extends JpaRepository<BillingRecord, Long> {
    Page<BillingRecord> findByOrganizationIdOrderByBilledAtDescIdDesc(Long organizationId, Pageable pageable);
}
