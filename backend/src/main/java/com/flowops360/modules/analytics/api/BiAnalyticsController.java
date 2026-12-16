package com.flowops360.modules.analytics.api;

import com.flowops360.modules.analytics.application.AiIntelligenceService;
import com.flowops360.modules.analytics.application.BiAnalyticsService;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.AnalyticsJobResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.BiDashboardResponse;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Business Intelligence", description = "Organization-scoped KPI dashboards, trends & AI job telemetry")
public class BiAnalyticsController {

    private final BiAnalyticsService biAnalyticsService;
    private final AiIntelligenceService aiIntelligenceService;

    public BiAnalyticsController(
            BiAnalyticsService biAnalyticsService,
            AiIntelligenceService aiIntelligenceService
    ) {
        this.biAnalyticsService = biAnalyticsService;
        this.aiIntelligenceService = aiIntelligenceService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Get BI metrics (revenue, net sales, inventory valuation, top SKUs, warehouse & trends)")
    public ApiResponse<BiDashboardResponse> dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.ok(biAnalyticsService.getDashboard(requireOrgId(), startDate, endDate, warehouseId));
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "List AI analytics execution jobs and fallback/failure history")
    public ApiResponse<PageResponse<AnalyticsJobResponse>> jobs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(aiIntelligenceService.listJobs(
                requireOrgId(), PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
