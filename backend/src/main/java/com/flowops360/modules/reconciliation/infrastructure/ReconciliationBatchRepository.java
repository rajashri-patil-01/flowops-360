package com.flowops360.modules.reconciliation.infrastructure;

import com.flowops360.modules.reconciliation.domain.ReconciliationBatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReconciliationBatchRepository extends JpaRepository<ReconciliationBatch, Long> {

    Optional<ReconciliationBatch> findByIdAndOrganizationId(Long id, Long organizationId);

    Page<ReconciliationBatch> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);
}
