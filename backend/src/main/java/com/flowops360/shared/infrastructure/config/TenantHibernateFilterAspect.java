package com.flowops360.shared.infrastructure.config;

import com.flowops360.shared.application.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.hibernate.Session;
import org.springframework.stereotype.Component;

/**
 * Automatically enables Hibernate's tenantFilter on active EntityManager sessions
 * for all tenant-scoped service executions so cross-tenant queries are blocked at the ORM layer.
 */
@Aspect
@Component
public class TenantHibernateFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    @Before("within(com.flowops360.modules..*Service)")
    public void enableTenantFilter() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId != null && !TenantContext.isSuperAdmin()) {
            Session session = entityManager.unwrap(Session.class);
            session.enableFilter("tenantFilter").setParameter("organizationId", orgId);
        }
    }
}
