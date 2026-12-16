package com.flowops360.modules.analytics.api;

import com.flowops360.modules.analytics.application.AiIntelligenceService;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.AnomalyRecordResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ReviewDecisionRequest;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/anomalies")
@Tag(name = "Payment Anomalies", description = "Explainable anomaly detection signals & finance review workflow")
public class AnomalyController {

    private final AiIntelligenceService aiIntelligenceService;

    public AnomalyController(AiIntelligenceService aiIntelligenceService) {
        this.aiIntelligenceService = aiIntelligenceService;
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Scan tenant payments & reconciliation exceptions for anomalies via Python AI service")
    public ApiResponse<List<AnomalyRecordResponse>> scan() {
        return ApiResponse.ok("Anomaly scan completed",
                aiIntelligenceService.scanPaymentAnomalies(requireOrgId()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ANALYTICS:READ') or hasAuthority('PAYMENT:READ')")
    @Operation(summary = "List flagged payment and reconciliation anomaly signals")
    public ApiResponse<PageResponse<AnomalyRecordResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(aiIntelligenceService.listAnomalies(
                requireOrgId(), status, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasAuthority('PAYMENT:READ')")
    @Operation(summary = "Review a flagged anomaly signal")
    public ApiResponse<AnomalyRecordResponse> review(
            @PathVariable Long id,
            @Valid @RequestBody ReviewDecisionRequest request) {
        return ApiResponse.ok("Anomaly status updated",
                aiIntelligenceService.reviewAnomaly(requireOrgId(), id, request.status(), request.notes()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
