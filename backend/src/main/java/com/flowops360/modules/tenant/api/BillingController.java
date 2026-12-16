package com.flowops360.modules.tenant.api;

import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.BillingRecordResponse;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing")
@Tag(name = "Billing", description = "SaaS subscription billing history")
public class BillingController {

    private final SubscriptionService subscriptionService;

    public BillingController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('BILLING:READ')")
    @Operation(summary = "List tenant subscription billing records")
    public ApiResponse<PageResponse<BillingRecordResponse>> history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(subscriptionService.listBillingHistory(
                orgId, PageRequest.of(Math.max(page, 0), boundedSize)));
    }
}
