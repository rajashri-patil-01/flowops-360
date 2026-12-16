package com.flowops360.modules.identity.infrastructure;

import com.flowops360.modules.identity.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByNameAndOrganizationIdIsNull(String name);
}
