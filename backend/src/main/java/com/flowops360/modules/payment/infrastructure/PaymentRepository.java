package com.flowops360.modules.payment.infrastructure;

import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByIdAndOrganizationId(Long id, Long organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id AND p.organizationId = :orgId")
    Optional<Payment> findByIdAndOrganizationIdForUpdate(@Param("id") Long id, @Param("orgId") Long orgId);

    Optional<Payment> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<Payment> findByOrganizationIdAndGatewayTxnId(Long organizationId, String gatewayTxnId);

    Optional<Payment> findByGatewayTxnId(String gatewayTxnId);

    List<Payment> findByOrganizationIdAndOrderIdOrderByCreatedAtDesc(Long organizationId, Long orderId);

    List<Payment> findByOrganizationIdAndStatusIn(Long organizationId, List<PaymentStatus> statuses);

    List<Payment> findByStatusInAndExpiresAtBefore(List<PaymentStatus> statuses, Instant cutoff);

    @Query("""
            SELECT p FROM Payment p
            WHERE p.organizationId = :orgId
              AND (:status IS NULL OR p.status = :status)
              AND (:orderId IS NULL OR p.orderId = :orderId)
              AND (:search IS NULL OR LOWER(p.gatewayTxnId) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.idempotencyKey) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Page<Payment> search(@Param("orgId") Long organizationId,
                         @Param("status") PaymentStatus status,
                         @Param("orderId") Long orderId,
                         @Param("search") String search,
                         Pageable pageable);
}
