package com.flowops360.modules.catalog.infrastructure;

import com.flowops360.modules.catalog.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findByOrganizationIdAndActiveTrue(Long organizationId);
    List<Category> findByOrganizationIdOrderByNameAsc(Long organizationId);
    Optional<Category> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Category> findByOrganizationIdAndSlug(Long organizationId, String slug);
}
