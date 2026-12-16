package com.flowops360.modules.catalog.infrastructure;

import com.flowops360.modules.catalog.domain.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Product> findByOrganizationIdAndSku(Long organizationId, String sku);
    List<Product> findByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);
    List<Product> findByOrganizationId(Long organizationId);
    Page<Product> findByOrganizationIdAndActiveTrue(Long organizationId, Pageable pageable);

    @Query("""
            SELECT p FROM Product p
            WHERE p.organizationId = :orgId
              AND (:activeOnly = FALSE OR p.active = TRUE)
              AND (:categoryId IS NULL OR p.categoryId = :categoryId)
              AND (:search IS NULL OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Product> searchProducts(@Param("orgId") Long organizationId,
                                 @Param("activeOnly") boolean activeOnly,
                                 @Param("categoryId") Long categoryId,
                                 @Param("search") String search,
                                 Pageable pageable);

    @Query("""
            SELECT p FROM Product p
            WHERE p.organizationId = :orgId
              AND (:statusFilter = 'ALL'
                   OR (:statusFilter = 'ACTIVE' AND p.active = TRUE)
                   OR (:statusFilter = 'INACTIVE' AND p.active = FALSE))
              AND (:categoryId IS NULL OR p.categoryId = :categoryId)
              AND (:sku IS NULL OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :sku, '%')))
              AND (:search IS NULL OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:stockStatus IS NULL
                   OR (:stockStatus = 'OUT_OF_STOCK' AND COALESCE((SELECT SUM(i.onHandQuantity - i.reservedQuantity) FROM Inventory i WHERE i.organizationId = :orgId AND i.productId = p.id), 0) <= 0)
                   OR (:stockStatus = 'LOW_STOCK' AND COALESCE((SELECT SUM(i.onHandQuantity - i.reservedQuantity) FROM Inventory i WHERE i.organizationId = :orgId AND i.productId = p.id), 0) > 0
                        AND COALESCE((SELECT SUM(i.onHandQuantity - i.reservedQuantity) FROM Inventory i WHERE i.organizationId = :orgId AND i.productId = p.id), 0) <= p.reorderLevel)
                   OR (:stockStatus = 'IN_STOCK' AND COALESCE((SELECT SUM(i.onHandQuantity - i.reservedQuantity) FROM Inventory i WHERE i.organizationId = :orgId AND i.productId = p.id), 0) > p.reorderLevel))
            """)
    Page<Product> searchProductsAdvanced(@Param("orgId") Long organizationId,
                                         @Param("statusFilter") String statusFilter,
                                         @Param("categoryId") Long categoryId,
                                         @Param("sku") String sku,
                                         @Param("stockStatus") String stockStatus,
                                         @Param("search") String search,
                                         Pageable pageable);
}
