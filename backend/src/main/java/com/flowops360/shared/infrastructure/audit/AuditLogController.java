package com.flowops360.shared.infrastructure.audit;

import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/audit-logs")
@Tag(name = "Audit Logs", description = "Tenant-scoped immutable compliance and security audit trail")
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;

    public AuditLogController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public record AuditLogResponse(
            Long id, Long actorUserId, String action, String entityType, String entityId,
            String oldValues, String newValues, String correlationId, Instant createdAt) {
        static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(a.getId(), a.getActorUserId(), a.getAction(), a.getEntityType(),
                    a.getEntityId(), a.getOldValues(), a.getNewValues(), a.getCorrelationId(), a.getCreatedAt());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_LOG:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Search paginated security and business audit events")
    public ApiResponse<PageResponse<AuditLogResponse>> search(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        String normEntity = (entityType != null && !entityType.isBlank()) ? entityType.trim() : null;
        String normAction = (action != null && !action.isBlank()) ? action.trim() : null;
        String normSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        return ApiResponse.ok(PageResponse.from(
                auditLogRepository.search(orgId, normEntity, normAction, normSearch,
                        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                        .map(AuditLogResponse::from)));
    }
}
