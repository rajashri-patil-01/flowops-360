package com.flowops360.modules.identity.infrastructure;

import com.flowops360.modules.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    Optional<User> findByIdAndOrganizationId(Long id, Long organizationId);
    Page<User> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);
    long countByOrganizationIdAndStatus(Long organizationId, String status);
}
