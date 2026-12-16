package com.flowops360.modules.analytics.api;

import com.flowops360.modules.analytics.application.AiIntelligenceService;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ForecastSummaryResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.TriggerForecastRequest;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/forecasts")
@Tag(name = "Demand Forecasting", description = "Python Scikit-learn SKU demand forecasts & baseline model evaluation")
public class ForecastController {

    private final AiIntelligenceService aiIntelligenceService;

    public ForecastController(AiIntelligenceService aiIntelligenceService) {
        this.aiIntelligenceService = aiIntelligenceService;
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Run demand forecast evaluation & store model metrics via Python AI service")
    public ApiResponse<ForecastSummaryResponse> generate(@Valid @RequestBody TriggerForecastRequest request) {
        return ApiResponse.ok("Demand forecast generated",
                aiIntelligenceService.runDemandForecast(requireOrgId(), request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Get latest demand forecasts and model metrics per product")
    public ApiResponse<List<ForecastSummaryResponse>> listLatest() {
        return ApiResponse.ok(aiIntelligenceService.listLatestForecasts(requireOrgId()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
