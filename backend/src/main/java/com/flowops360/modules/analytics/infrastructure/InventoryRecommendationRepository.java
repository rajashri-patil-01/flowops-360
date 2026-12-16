package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.domain.InventoryRecommendation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InventoryRecommendationRepository extends JpaRepository<InventoryRecommendation, Long> {
    Page<InventoryRecommendation> findByOrganizationIdOrderByCreatedAtDescIdDesc(Long organizationId, Pageable pageable);
    Page<InventoryRecommendation> findByOrganizationIdAndStatusOrderByCreatedAtDescIdDesc(
            Long organizationId, String status, Pageable pageable);
    Optional<InventoryRecommendation> findByIdAndOrganizationId(Long id, Long organizationId);
}
