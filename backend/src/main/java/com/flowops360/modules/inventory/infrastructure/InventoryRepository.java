package com.flowops360.modules.inventory.infrastructure;

import com.flowops360.modules.inventory.domain.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByOrganizationIdAndWarehouseIdAndProductId(
            Long organizationId, Long warehouseId, Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i FROM Inventory i
            WHERE i.organizationId = :orgId
              AND i.warehouseId = :warehouseId
              AND i.productId = :productId
            """)
    Optional<Inventory> findForUpdate(@Param("orgId") Long organizationId,
                                      @Param("warehouseId") Long warehouseId,
                                      @Param("productId") Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i FROM Inventory i
            WHERE i.organizationId = :orgId
              AND i.productId = :productId
            ORDER BY i.warehouseId ASC
            """)
    List<Inventory> findByProductForUpdateOrdered(@Param("orgId") Long organizationId,
                                                  @Param("productId") Long productId);

    @Query("""
            SELECT i FROM Inventory i
            JOIN Product p ON p.id = i.productId
            JOIN Warehouse w ON w.id = i.warehouseId
            WHERE i.organizationId = :orgId
              AND (:warehouseId IS NULL OR i.warehouseId = :warehouseId)
              AND (:productId IS NULL OR i.productId = :productId)
              AND (:lowStockOnly = FALSE OR (i.onHandQuantity - i.reservedQuantity) <= COALESCE(i.reorderLevelOverride, p.reorderLevel))
              AND (:search IS NULL OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(w.code) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Inventory> searchInventory(@Param("orgId") Long organizationId,
                                    @Param("warehouseId") Long warehouseId,
                                    @Param("productId") Long productId,
                                    @Param("lowStockOnly") boolean lowStockOnly,
                                    @Param("search") String search,
                                    Pageable pageable);

    @Query("""
            SELECT i FROM Inventory i
            JOIN Product p ON p.id = i.productId
            WHERE i.organizationId = :orgId
              AND (i.onHandQuantity - i.reservedQuantity) <= COALESCE(i.reorderLevelOverride, p.reorderLevel)
            ORDER BY (i.onHandQuantity - i.reservedQuantity) ASC
            """)
    List<Inventory> findLowStockItems(@Param("orgId") Long organizationId);

    List<Inventory> findAllByOrganizationId(Long organizationId);

    @Query("""
            SELECT i.productId,
                   COALESCE(SUM(i.onHandQuantity), 0),
                   COALESCE(SUM(i.reservedQuantity), 0)
            FROM Inventory i
            WHERE i.organizationId = :orgId
              AND i.productId IN :productIds
            GROUP BY i.productId
            """)
    List<Object[]> sumStockByProductIds(@Param("orgId") Long organizationId,
                                        @Param("productIds") Collection<Long> productIds);
}
