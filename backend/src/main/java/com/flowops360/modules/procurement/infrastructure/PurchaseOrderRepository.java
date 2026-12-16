package com.flowops360.modules.procurement.infrastructure;

import com.flowops360.modules.procurement.domain.PurchaseOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    Optional<PurchaseOrder> findByIdAndOrganizationId(Long id, Long organizationId);
    Page<PurchaseOrder> findByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId, Pageable pageable);
}
