package com.flowops360.modules.inventory.infrastructure;

import com.flowops360.modules.inventory.domain.Warehouse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    Optional<Warehouse> findByIdAndOrganizationId(Long id, Long organizationId);

    Optional<Warehouse> findByOrganizationIdAndCode(Long organizationId, String code);

    long countByOrganizationIdAndActiveTrue(Long organizationId);

    List<Warehouse> findByOrganizationIdAndActiveTrueOrderByFulfillmentPriorityAsc(Long organizationId);

    @Query("""
            SELECT w FROM Warehouse w
            WHERE w.organizationId = :orgId
              AND (:active IS NULL OR w.active = :active)
              AND (:search IS NULL OR LOWER(w.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(w.code) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Warehouse> search(@Param("orgId") Long organizationId,
                           @Param("active") Boolean active,
                           @Param("search") String search,
                           Pageable pageable);
}
