package com.flowops360.modules.inventory.infrastructure;

import com.flowops360.modules.inventory.domain.StockAdjustment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    Optional<StockAdjustment> findByIdAndOrganizationId(Long id, Long organizationId);

    Page<StockAdjustment> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);
}
