package com.flowops360.modules.inventory.infrastructure;

import com.flowops360.modules.inventory.domain.MovementType;
import com.flowops360.modules.inventory.domain.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    @Query("""
            SELECT m FROM StockMovement m
            WHERE m.organizationId = :orgId
              AND (:warehouseId IS NULL OR m.warehouseId = :warehouseId)
              AND (:productId IS NULL OR m.productId = :productId)
              AND (:movementType IS NULL OR m.movementType = :movementType)
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    Page<StockMovement> searchMovements(@Param("orgId") Long organizationId,
                                        @Param("warehouseId") Long warehouseId,
                                        @Param("productId") Long productId,
                                        @Param("movementType") MovementType movementType,
                                        Pageable pageable);
}
