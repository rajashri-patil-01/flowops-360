package com.flowops360.modules.catalog.infrastructure;

import com.flowops360.modules.catalog.domain.ProductPriceHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductPriceHistoryRepository extends JpaRepository<ProductPriceHistory, Long> {
    List<ProductPriceHistory> findByOrganizationIdAndProductIdOrderByCreatedAtDescIdDesc(
            Long organizationId, Long productId);
}
