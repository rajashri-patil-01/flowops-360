package com.flowops360.shared.domain;

import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * Base entity for all organization-scoped multi-tenant aggregates.
 * Enforces automatic organizationId assignment on persist and validates tenant ownership on update.
 */
@MappedSuperclass
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "organizationId", type = Long.class))
@Filter(name = "tenantFilter", condition = "organization_id = :organizationId")
public abstract class BaseTenantEntity extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @PrePersist
    protected void bindTenantOnPersist() {
        if (this.organizationId == null) {
            Long currentOrgId = TenantContext.getOrganizationId();
            if (currentOrgId == null) {
                throw new TenantAccessDeniedException("Tenant context is required to persist tenant-scoped entity");
            }
            this.organizationId = currentOrgId;
        }
    }

    @PreUpdate
    protected void verifyTenantOnUpdate() {
        Long currentOrgId = TenantContext.getOrganizationId();
        if (currentOrgId != null && !TenantContext.isSuperAdmin() && !currentOrgId.equals(this.organizationId)) {
            throw new TenantAccessDeniedException("Cross-tenant entity mutation blocked");
        }
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    public Long getVersion() {
        return version;
    }
}
