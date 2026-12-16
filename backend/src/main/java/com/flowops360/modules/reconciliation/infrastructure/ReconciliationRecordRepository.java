package com.flowops360.modules.reconciliation.infrastructure;

import com.flowops360.modules.reconciliation.domain.ReconciliationMatchStatus;
import com.flowops360.modules.reconciliation.domain.ReconciliationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReconciliationRecordRepository extends JpaRepository<ReconciliationRecord, Long> {

    Optional<ReconciliationRecord> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndExternalTxnIdAndMatchStatusIn(
            Long organizationId, String externalTxnId, List<ReconciliationMatchStatus> statuses);

    List<ReconciliationRecord> findByOrganizationIdAndBatchIdOrderByIdAsc(Long organizationId, Long batchId);

    @Query("""
            SELECT r FROM ReconciliationRecord r
            WHERE r.organizationId = :orgId
              AND (:batchId IS NULL OR r.batchId = :batchId)
              AND (:matchStatus IS NULL OR r.matchStatus = :matchStatus)
              AND (:search IS NULL OR LOWER(r.externalTxnId) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(r.externalOrderRef) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY r.id DESC
            """)
    Page<ReconciliationRecord> search(@Param("orgId") Long organizationId,
                                      @Param("batchId") Long batchId,
                                      @Param("matchStatus") ReconciliationMatchStatus matchStatus,
                                      @Param("search") String search,
                                      Pageable pageable);
}
