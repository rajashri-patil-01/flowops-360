package com.flowops360.shared.infrastructure.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.shared.application.CorrelationIdHolder;
import com.flowops360.shared.application.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void record(String action, String entityType, Object entityId, Object oldState, Object newState) {
        AuditLog entry = new AuditLog(
                TenantContext.getOrganizationId(),
                TenantContext.getUserId(),
                action,
                entityType,
                String.valueOf(entityId),
                toJson(oldState),
                toJson(newState),
                null,
                CorrelationIdHolder.getOrGenerate()
        );
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> findByEntity(Long organizationId, String entityType, String entityId, Pageable pageable) {
        return auditLogRepository.findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
                organizationId, entityType, entityId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> findAllForOrg(Long organizationId, Pageable pageable) {
        return auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId, pageable);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize audit payload for {}: {}", value.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }
}
