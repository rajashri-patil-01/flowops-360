package com.flowops360.shared.infrastructure.outbox;

import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Event Monitoring", description = "Transactional outbox & consumer processing log monitoring")
public class EventMonitorController {

    private final OutboxEventRepository outboxRepository;
    private final EventProcessingLogRepository logRepository;

    public EventMonitorController(OutboxEventRepository outboxRepository, EventProcessingLogRepository logRepository) {
        this.outboxRepository = outboxRepository;
        this.logRepository = logRepository;
    }

    @GetMapping("/outbox")
    @PreAuthorize("hasAuthority('EVENT:MONITOR') or hasAuthority('AUDIT_LOG:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "List outbox events for organization")
    public ApiResponse<PageResponse<OutboxEvent>> listOutbox(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(outboxRepository.findByOrganizationIdOrderByCreatedAtDesc(
                requireOrgId(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))));
    }

    @PostMapping("/outbox/{id}/retry")
    @PreAuthorize("hasAuthority('EVENT:MONITOR') or hasAuthority('AUDIT_LOG:READ')")
    @Transactional
    @Operation(summary = "Reset a failed outbox event for immediate retry")
    public ApiResponse<OutboxEvent> retryOutbox(@PathVariable Long id) {
        OutboxEvent event = outboxRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("OutboxEvent", id));
        event.resetForManualRetry();
        return ApiResponse.ok("Outbox event queued for retry", outboxRepository.save(event));
    }

    @GetMapping("/processing-logs")
    @PreAuthorize("hasAuthority('EVENT:MONITOR') or hasAuthority('AUDIT_LOG:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "List consumer event processing logs")
    public ApiResponse<PageResponse<EventProcessingLog>> listProcessingLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(logRepository.findByOrganizationIdOrderByProcessedAtDesc(
                requireOrgId(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
