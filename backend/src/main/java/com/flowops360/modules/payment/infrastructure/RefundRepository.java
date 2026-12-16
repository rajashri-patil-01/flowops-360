package com.flowops360.modules.payment.infrastructure;

import com.flowops360.modules.payment.domain.Refund;
import com.flowops360.modules.payment.domain.RefundStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Refund> findByOrganizationIdAndPaymentIdOrderByCreatedAtDesc(Long organizationId, Long paymentId);

    @Query("""
            SELECT COALESCE(SUM(r.amount), 0) FROM Refund r
            WHERE r.organizationId = :orgId
              AND r.paymentId = :paymentId
              AND r.status IN :activeStatuses
            """)
    BigDecimal sumActiveRefundsForPayment(@Param("orgId") Long organizationId,
                                          @Param("paymentId") Long paymentId,
                                          @Param("activeStatuses") List<RefundStatus> activeStatuses);

    @Query("""
            SELECT r FROM Refund r
            WHERE r.organizationId = :orgId
              AND (:status IS NULL OR r.status = :status)
              AND (:paymentId IS NULL OR r.paymentId = :paymentId)
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    Page<Refund> search(@Param("orgId") Long organizationId,
                        @Param("status") RefundStatus status,
                        @Param("paymentId") Long paymentId,
                        Pageable pageable);
}
