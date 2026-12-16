package com.flowops360.modules.tenant.application;

import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.OrganizationOverviewResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.PlatformOrgSummaryResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SubscriptionResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.UpdateOrganizationProfileRequest;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.UpdateTenantConfigurationRequest;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.domain.SubscriptionPlan;
import com.flowops360.modules.tenant.domain.TenantConfiguration;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import com.flowops360.modules.tenant.domain.UsageMetric;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.modules.tenant.infrastructure.SubscriptionPlanRepository;
import com.flowops360.modules.tenant.infrastructure.TenantConfigurationRepository;
import com.flowops360.modules.tenant.infrastructure.TenantSubscriptionRepository;
import com.flowops360.modules.tenant.infrastructure.UsageMetricRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;

@Service
public class TenantAdminService {

    private final OrganizationRepository organizationRepository;
    private final TenantConfigurationRepository configurationRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final UsageMetricRepository usageRepository;
    private final UserRepository userRepository;
    private final WarehouseRepository warehouseRepository;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;

    public TenantAdminService(
            OrganizationRepository organizationRepository,
            TenantConfigurationRepository configurationRepository,
            TenantSubscriptionRepository subscriptionRepository,
            SubscriptionPlanRepository planRepository,
            UsageMetricRepository usageRepository,
            UserRepository userRepository,
            WarehouseRepository warehouseRepository,
            SubscriptionService subscriptionService,
            AuditService auditService
    ) {
        this.organizationRepository = organizationRepository;
        this.configurationRepository = configurationRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.usageRepository = usageRepository;
        this.userRepository = userRepository;
        this.warehouseRepository = warehouseRepository;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
    }

    @Transactional
    public OrganizationOverviewResponse getOrganizationOverview(Long orgId) {
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", orgId));
        TenantConfiguration cfg = configurationRepository.findByOrganizationId(orgId)
                .orElseGet(() -> configurationRepository.save(new TenantConfiguration(orgId)));
        SubscriptionResponse sub = subscriptionService.getCurrentSubscription(orgId);
        return OrganizationOverviewResponse.from(org, cfg, sub);
    }

    @Transactional
    public OrganizationOverviewResponse updateOrganizationProfile(Long orgId, UpdateOrganizationProfileRequest req) {
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", orgId));
        org.updateProfile(req.name().trim(), req.taxId(), req.contactEmail().trim().toLowerCase(),
                req.baseCurrency(), req.timezone().trim());
        organizationRepository.save(org);
        auditService.record("ORGANIZATION_PROFILE_UPDATED", "ORGANIZATION", orgId, null,
                Map.of("name", org.getName(), "currency", org.getBaseCurrency()));
        return getOrganizationOverview(orgId);
    }

    @Transactional
    public OrganizationOverviewResponse updateTenantConfiguration(Long orgId, UpdateTenantConfigurationRequest req) {
        TenantConfiguration cfg = configurationRepository.findByOrganizationId(orgId)
                .orElseGet(() -> new TenantConfiguration(orgId));
        cfg.updateSettings(req.reservationTtlMinutes(), req.orderExpiryMinutes(), req.defaultTaxRate(),
                req.allowBackorders(), req.autoSplitWarehouses(), req.invoicePrefix());
        configurationRepository.save(cfg);
        auditService.record("TENANT_CONFIG_UPDATED", "TENANT_CONFIGURATION", orgId, null,
                Map.of("invoicePrefix", cfg.getInvoicePrefix(), "defaultTaxRate", cfg.getDefaultTaxRate()));
        return getOrganizationOverview(orgId);
    }

    @Transactional(readOnly = true)
    public PageResponse<PlatformOrgSummaryResponse> listAllOrganizationsForSuperAdmin(Pageable pageable) {
        String ym = YearMonth.now(ZoneOffset.UTC).toString();
        Page<PlatformOrgSummaryResponse> page = organizationRepository.findAll(pageable).map(org -> {
            TenantSubscription sub = subscriptionRepository
                    .findTopByOrganizationIdOrderByCreatedAtDescIdDesc(org.getId())
                    .orElse(null);
            String planCode = "NONE";
            String subStatus = "NONE";
            if (sub != null) {
                planCode = planRepository.findById(sub.getPlanId()).map(SubscriptionPlan::getCode).orElse("UNKNOWN");
                subStatus = sub.getStatus().name();
            }
            int users = (int) userRepository.countByOrganizationIdAndStatus(org.getId(), "ACTIVE");
            int wh = (int) warehouseRepository.countByOrganizationIdAndActiveTrue(org.getId());
            int orders = usageRepository.findByOrganizationIdAndPeriodYm(org.getId(), ym)
                    .map(UsageMetric::getOrdersCount).orElse(0);
            return new PlatformOrgSummaryResponse(
                    org.getId(), org.getCode(), org.getName(), org.getContactEmail(),
                    org.getStatus(), planCode, subStatus, users, wh, orders, org.getCreatedAt());
        });
        return PageResponse.from(page);
    }
}
