package com.flowops360.modules.tenant.api;

import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.CancelSubscriptionRequest;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.PlanResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SubscriptionResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SwitchPlanRequest;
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
@RequestMapping("/api/v1/subscriptions")
@Tag(name = "Subscriptions", description = "SaaS plan catalog, upgrades/downgrades, usage limits & cancellation")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping("/plans")
    @Operation(summary = "List active SaaS subscription plans and enabled features")
    public ApiResponse<List<PlanResponse>> listPlans() {
        return ApiResponse.ok(subscriptionService.listActivePlans());
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('ORG:READ_SELF') or hasAuthority('SUBSCRIPTION:MANAGE')")
    @Operation(summary = "Get current organization subscription status and live usage metrics")
    public ApiResponse<SubscriptionResponse> current() {
        return ApiResponse.ok(subscriptionService.getCurrentSubscription(requireOrgId()));
    }

    @PostMapping("/switch")
    @PreAuthorize("hasAuthority('SUBSCRIPTION:MANAGE')")
    @Operation(summary = "Subscribe, upgrade, or downgrade organization plan via sandbox billing provider")
    public ApiResponse<SubscriptionResponse> switchPlan(@Valid @RequestBody SwitchPlanRequest request) {
        return ApiResponse.ok("Subscription plan updated",
                subscriptionService.switchPlan(requireOrgId(), request));
    }

    @PostMapping("/cancel")
    @PreAuthorize("hasAuthority('SUBSCRIPTION:MANAGE')")
    @Operation(summary = "Cancel active organization subscription")
    public ApiResponse<SubscriptionResponse> cancel(@Valid @RequestBody CancelSubscriptionRequest request) {
        return ApiResponse.ok("Subscription cancelled",
                subscriptionService.cancelSubscription(requireOrgId(), request.reason()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
