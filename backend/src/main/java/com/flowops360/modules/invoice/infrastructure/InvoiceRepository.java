package com.flowops360.modules.invoice.infrastructure;

import com.flowops360.modules.invoice.domain.Invoice;
import com.flowops360.modules.invoice.domain.InvoiceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<Invoice> findWithItemsByIdAndOrganizationId(Long id, Long organizationId);

    @EntityGraph(attributePaths = "items")
    Optional<Invoice> findWithItemsByOrderIdAndOrganizationId(Long orderId, Long organizationId);

    Optional<Invoice> findByOrderId(Long orderId);

    @Query("""
            SELECT i FROM Invoice i
            WHERE i.organizationId = :orgId
              AND (:status IS NULL OR i.status = :status)
              AND (:search IS NULL
                   OR LOWER(i.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR CONCAT(i.orderId, '') = :search)
            ORDER BY i.issuedAt DESC, i.id DESC
            """)
    Page<Invoice> search(@Param("orgId") Long organizationId,
                         @Param("status") InvoiceStatus status,
                         @Param("search") String search,
                         Pageable pageable);
}
