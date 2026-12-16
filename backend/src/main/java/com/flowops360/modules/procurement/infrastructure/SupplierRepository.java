package com.flowops360.modules.procurement.infrastructure;

import com.flowops360.modules.procurement.domain.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    Optional<Supplier> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Supplier> findByOrganizationIdAndCode(Long organizationId, String code);

    @Query("""
            SELECT s FROM Supplier s
            WHERE s.organizationId = :orgId
              AND (:search IS NULL OR LOWER(s.code) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(s.email) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Supplier> search(@Param("orgId") Long organizationId, @Param("search") String search, Pageable pageable);
}
