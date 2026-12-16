package com.flowops360.modules.tenant.infrastructure;

import com.flowops360.modules.tenant.domain.TenantConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TenantConfigurationRepository extends JpaRepository<TenantConfiguration, Long> {
    Optional<TenantConfiguration> findByOrganizationId(Long organizationId);
}
