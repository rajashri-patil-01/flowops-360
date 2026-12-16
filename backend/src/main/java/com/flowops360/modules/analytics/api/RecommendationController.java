package com.flowops360.modules.analytics.api;

import com.flowops360.modules.analytics.application.AiIntelligenceService;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.InventoryRecommendationResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ReviewDecisionRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.TriggerInventoryIntelRequest;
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
@RequestMapping("/api/v1/recommendations")
@Tag(name = "Inventory Intelligence", description = "Low-stock prediction, depletion dates, safety stock & reorder advisories")
public class RecommendationController {

    private final AiIntelligenceService aiIntelligenceService;

    public RecommendationController(AiIntelligenceService aiIntelligenceService) {
        this.aiIntelligenceService = aiIntelligenceService;
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Analyze warehouse stock levels and generate advisory reorder recommendations")
    public ApiResponse<List<InventoryRecommendationResponse>> generate(
            @Valid @RequestBody(required = false) TriggerInventoryIntelRequest request) {
        Integer lead = request != null ? request.leadTimeDays() : 7;
        return ApiResponse.ok("Inventory intelligence completed",
                aiIntelligenceService.generateInventoryIntelligence(requireOrgId(), lead));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "List advisory inventory recommendations")
    public ApiResponse<PageResponse<InventoryRecommendationResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(aiIntelligenceService.listRecommendations(
                requireOrgId(), status, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST') or hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "Human approval/dismissal of advisory inventory recommendation")
    public ApiResponse<InventoryRecommendationResponse> review(
            @PathVariable Long id,
            @Valid @RequestBody ReviewDecisionRequest request) {
        return ApiResponse.ok("Recommendation updated",
                aiIntelligenceService.reviewRecommendation(requireOrgId(), id, request.status()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
