package com.flowops360.modules.customer.infrastructure;

import com.flowops360.modules.customer.domain.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Customer> findByOrganizationIdAndUserId(Long organizationId, Long userId);
    Optional<Customer> findByOrganizationIdAndEmailIgnoreCase(Long organizationId, String email);
    List<Customer> findByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);
    Page<Customer> findByOrganizationId(Long organizationId, Pageable pageable);

    @Query("""
            SELECT c FROM Customer c
            WHERE c.organizationId = :orgId
              AND (:search IS NULL OR LOWER(c.customerCode) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(c.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(c.companyName, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Customer> search(@Param("orgId") Long organizationId, @Param("search") String search, Pageable pageable);
}
