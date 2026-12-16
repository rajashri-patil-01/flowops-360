package com.flowops360.modules.tenant.api;

import com.flowops360.modules.tenant.application.TenantAdminService;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.OrganizationOverviewResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.PlatformOrgSummaryResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.UpdateOrganizationProfileRequest;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.UpdateTenantConfigurationRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Organizations", description = "Tenant profile, configuration & platform super-admin overview")
public class OrganizationAdminController {

    private final TenantAdminService tenantAdminService;

    public OrganizationAdminController(TenantAdminService tenantAdminService) {
        this.tenantAdminService = tenantAdminService;
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('ORG:READ_SELF')")
    @Operation(summary = "Get current organization profile, tenant settings & subscription summary")
    public ApiResponse<OrganizationOverviewResponse> current() {
        return ApiResponse.ok(tenantAdminService.getOrganizationOverview(requireOrgId()));
    }

    @PutMapping("/current/profile")
    @PreAuthorize("hasAuthority('ORG:UPDATE_SELF')")
    @Operation(summary = "Update current organization profile")
    public ApiResponse<OrganizationOverviewResponse> updateProfile(
            @Valid @RequestBody UpdateOrganizationProfileRequest request) {
        return ApiResponse.ok("Organization profile updated",
                tenantAdminService.updateOrganizationProfile(requireOrgId(), request));
    }

    @PutMapping("/current/configuration")
    @PreAuthorize("hasAuthority('ORG:UPDATE_SELF')")
    @Operation(summary = "Update tenant-specific order/inventory/invoice configuration")
    public ApiResponse<OrganizationOverviewResponse> updateConfiguration(
            @Valid @RequestBody UpdateTenantConfigurationRequest request) {
        return ApiResponse.ok("Tenant configuration updated",
                tenantAdminService.updateTenantConfiguration(requireOrgId(), request));
    }

    @GetMapping("/platform")
    @PreAuthorize("hasAuthority('ORG:MANAGE_ALL')")
    @Operation(summary = "Platform Super-Admin summary across all onboarded organizations")
    public ApiResponse<PageResponse<PlatformOrgSummaryResponse>> platformOverview(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(tenantAdminService.listAllOrganizationsForSuperAdmin(
                PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
