package com.flowops360.shared.application;

import org.slf4j.MDC;

/**
 * Thread-bound tenant & actor security context populated by the JWT authentication filter
 * and cleared strictly after each HTTP request or background job unit of work.
 */
public final class TenantContext {

    private static final ThreadLocal<Long> ORGANIZATION_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SUPER_ADMIN = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private TenantContext() {
    }

    public static void setContext(Long organizationId, Long userId, boolean superAdmin) {
        ORGANIZATION_ID.set(organizationId);
        USER_ID.set(userId);
        SUPER_ADMIN.set(superAdmin);
        if (organizationId != null) {
            MDC.put("organizationId", String.valueOf(organizationId));
        }
        if (userId != null) {
            MDC.put("userId", String.valueOf(userId));
        }
    }

    public static Long getOrganizationId() {
        return ORGANIZATION_ID.get();
    }

    public static Long getUserId() {
        return USER_ID.get();
    }

    public static boolean isSuperAdmin() {
        return Boolean.TRUE.equals(SUPER_ADMIN.get());
    }

    public static void clear() {
        ORGANIZATION_ID.remove();
        USER_ID.remove();
        SUPER_ADMIN.remove();
        MDC.remove("organizationId");
        MDC.remove("userId");
    }
}
