package com.flowops360.shared.infrastructure.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Page<AuditLog> findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
            Long organizationId, String entityType, String entityId, Pageable pageable);

    Page<AuditLog> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE a.organizationId = :orgId
              AND (:entityType IS NULL OR UPPER(a.entityType) = UPPER(:entityType))
              AND (:action IS NULL OR UPPER(a.action) LIKE UPPER(CONCAT('%', :action, '%')))
              AND (:search IS NULL OR LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(a.entityType) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(a.entityId) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY a.createdAt DESC, a.id DESC
            """)
    Page<AuditLog> search(@Param("orgId") Long organizationId,
                          @Param("entityType") String entityType,
                          @Param("action") String action,
                          @Param("search") String search,
                          Pageable pageable);
}
