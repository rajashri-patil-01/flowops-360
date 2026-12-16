package com.flowops360.modules.tenant.application;

import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.BillingRecordResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.PlanResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SubscriptionResponse;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SwitchPlanRequest;
import com.flowops360.modules.tenant.application.port.BillingProviderPort;
import com.flowops360.modules.tenant.application.port.BillingProviderPort.BillingChargeResult;
import com.flowops360.modules.tenant.domain.BillingRecord;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.domain.PlanFeature;
import com.flowops360.modules.tenant.domain.SubscriptionPlan;
import com.flowops360.modules.tenant.domain.SubscriptionStatus;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import com.flowops360.modules.tenant.domain.UsageMetric;
import com.flowops360.modules.tenant.infrastructure.BillingRecordRepository;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.modules.tenant.infrastructure.SubscriptionPlanRepository;
import com.flowops360.modules.tenant.infrastructure.TenantSubscriptionRepository;
import com.flowops360.modules.tenant.infrastructure.UsageMetricRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ErrorCode;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.SubscriptionLimitExceededException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
public class SubscriptionService {

    private final SubscriptionPlanRepository planRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final BillingRecordRepository billingRepository;
    private final UsageMetricRepository usageRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final WarehouseRepository warehouseRepository;
    private final BillingProviderPort billingProvider;
    private final AuditService auditService;

    public SubscriptionService(
            SubscriptionPlanRepository planRepository,
            TenantSubscriptionRepository subscriptionRepository,
            BillingRecordRepository billingRepository,
            UsageMetricRepository usageRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            WarehouseRepository warehouseRepository,
            BillingProviderPort billingProvider,
            AuditService auditService
    ) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.billingRepository = billingRepository;
        this.usageRepository = usageRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.warehouseRepository = warehouseRepository;
        this.billingProvider = billingProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "subscriptionPlans")
    public List<PlanResponse> listActivePlans() {
        return planRepository.findByActiveTrueOrderByMonthlyPriceAsc().stream()
                .map(PlanResponse::from)
                .toList();
    }

    @Transactional
    public SubscriptionResponse startTrialSubscription(Long orgId) {
        SubscriptionPlan trialPlan = planRepository.findWithFeaturesByCodeIgnoreCase("TRIAL")
                .orElseThrow(() -> new BusinessException("TRIAL subscription plan is not configured"));
        Instant now = Instant.now();
        Instant ends = now.plus(trialPlan.getTrialDays(), ChronoUnit.DAYS);
        TenantSubscription sub = subscriptionRepository.save(new TenantSubscription(
                orgId, trialPlan.getId(), SubscriptionStatus.TRIALING, "MONTHLY",
                ends, now, ends, "Initial organization trial"));
        UsageMetric usage = syncUsage(orgId);
        auditService.record("SUBSCRIPTION_TRIAL_STARTED", "SUBSCRIPTION", sub.getId(), null,
                Map.of("planCode", trialPlan.getCode(), "trialEndsAt", ends.toString()));
        return SubscriptionResponse.from(sub, trialPlan, usage, now);
    }

    @Transactional
    public SubscriptionResponse getCurrentSubscription(Long orgId) {
        TenantSubscription sub = getOrProvisionTrial(orgId);
        SubscriptionPlan plan = requirePlan(sub.getPlanId());
        UsageMetric usage = syncUsage(orgId);
        return SubscriptionResponse.from(sub, plan, usage, Instant.now());
    }

    @Transactional
    public SubscriptionResponse switchPlan(Long orgId, SwitchPlanRequest request) {
        SubscriptionPlan targetPlan = planRepository.findWithFeaturesByCodeIgnoreCase(request.planCode().trim())
                .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", request.planCode()));
        if (!targetPlan.isActive()) {
            throw new BusinessException("Subscription plan is inactive: " + targetPlan.getCode());
        }

        String cycle = "ANNUAL".equalsIgnoreCase(request.billingCycle()) ? "ANNUAL" : "MONTHLY";
        BigDecimal price = "ANNUAL".equals(cycle) ? targetPlan.getAnnualPrice() : targetPlan.getMonthlyPrice();

        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", orgId));
        BillingChargeResult charge = billingProvider.chargeSubscription(
                orgId, targetPlan.getCode(), cycle, price, org.getBaseCurrency());
        if (!charge.succeeded()) {
            throw new BusinessException(ErrorCode.PAYMENT_GATEWAY_ERROR,
                    "Subscription charge failed: " + charge.failureReason());
        }

        Instant now = Instant.now();
        Instant periodEnd = "ANNUAL".equals(cycle)
                ? now.plus(365, ChronoUnit.DAYS)
                : now.plus(30, ChronoUnit.DAYS);

        TenantSubscription sub = getOrProvisionTrial(orgId);
        String oldPlanId = String.valueOf(sub.getPlanId());
        sub.switchPlan(targetPlan.getId(), SubscriptionStatus.ACTIVE, cycle, now, periodEnd,
                "Switched to " + targetPlan.getCode() + " (" + cycle + ")");
        TenantSubscription saved = subscriptionRepository.save(sub);

        billingRepository.save(new BillingRecord(
                orgId, saved.getId(), charge.invoiceReference(), price, org.getBaseCurrency(),
                "PAID", billingProvider.providerName(),
                targetPlan.getName() + " (" + cycle + ") subscription charge", now, now));

        UsageMetric usage = syncUsage(orgId);
        auditService.record("SUBSCRIPTION_PLAN_SWITCHED", "SUBSCRIPTION", saved.getId(),
                Map.of("planId", oldPlanId), Map.of("planCode", targetPlan.getCode(), "cycle", cycle));
        return SubscriptionResponse.from(saved, targetPlan, usage, now);
    }

    @Transactional
    public SubscriptionResponse cancelSubscription(Long orgId, String reason) {
        TenantSubscription sub = subscriptionRepository.findTopByOrganizationIdOrderByCreatedAtDescIdDesc(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription for organization", orgId));
        sub.cancel(reason);
        TenantSubscription saved = subscriptionRepository.save(sub);
        SubscriptionPlan plan = requirePlan(saved.getPlanId());
        UsageMetric usage = syncUsage(orgId);
        auditService.record("SUBSCRIPTION_CANCELLED", "SUBSCRIPTION", saved.getId(), null, Map.of("reason", reason));
        return SubscriptionResponse.from(saved, plan, usage, Instant.now());
    }

    @Transactional(readOnly = true)
    public PageResponse<BillingRecordResponse> listBillingHistory(Long orgId, Pageable pageable) {
        return PageResponse.from(
                billingRepository.findByOrganizationIdOrderByBilledAtDescIdDesc(orgId, pageable)
                        .map(BillingRecordResponse::from));
    }

    /**
     * Enforces active subscription + feature access flag for gated modules (AI, Reports, Reconciliation).
     */
    @Transactional
    public void requireFeature(Long orgId, String featureCode) {
        TenantSubscription sub = requireEffectiveSubscriptionIfPresent(orgId);
        if (sub == null) {
            return;
        }
        SubscriptionPlan plan = requirePlan(sub.getPlanId());
        boolean enabled = plan.getFeatures().stream()
                .anyMatch(f -> f.isEnabled() && f.getFeatureCode().equalsIgnoreCase(featureCode));
        if (!enabled) {
            throw new BusinessException(ErrorCode.FEATURE_NOT_ENABLED,
                    "Feature '" + featureCode + "' requires a higher subscription tier (current=" + plan.getCode() + ")");
        }
    }

    @Transactional
    public void enforceWarehouseQuota(Long orgId) {
        TenantSubscription sub = requireEffectiveSubscriptionIfPresent(orgId);
        if (sub == null) {
            return;
        }
        SubscriptionPlan plan = requirePlan(sub.getPlanId());
        long activeWarehouses = warehouseRepository.countByOrganizationIdAndActiveTrue(orgId);
        if (activeWarehouses >= plan.getMaxWarehouses()) {
            throw new SubscriptionLimitExceededException(
                    "Warehouse limit (" + plan.getMaxWarehouses() + ") reached on plan " + plan.getCode());
        }
    }

    @Transactional
    public void enforceUserQuota(Long orgId) {
        TenantSubscription sub = requireEffectiveSubscriptionIfPresent(orgId);
        if (sub == null) {
            return;
        }
        SubscriptionPlan plan = requirePlan(sub.getPlanId());
        long activeUsers = userRepository.countByOrganizationIdAndStatus(orgId, "ACTIVE");
        if (activeUsers >= plan.getMaxUsers()) {
            throw new SubscriptionLimitExceededException(
                    "User seat limit (" + plan.getMaxUsers() + ") reached on plan " + plan.getCode());
        }
    }

    @Transactional
    public void enforceAndTrackMonthlyOrder(Long orgId) {
        TenantSubscription sub = requireEffectiveSubscriptionIfPresent(orgId);
        UsageMetric usage = syncUsage(orgId);
        if (sub != null) {
            SubscriptionPlan plan = requirePlan(sub.getPlanId());
            if (usage.getOrdersCount() >= plan.getMaxMonthlyOrders()) {
                throw new SubscriptionLimitExceededException(
                        "Monthly order quota (" + plan.getMaxMonthlyOrders() + ") reached on plan " + plan.getCode());
            }
        }
        usage.incrementOrders();
        usageRepository.save(usage);
    }

    @Transactional
    public void trackAiCall(Long orgId) {
        UsageMetric usage = syncUsage(orgId);
        usage.incrementAiCalls();
        usageRepository.save(usage);
    }

    private TenantSubscription requireEffectiveSubscriptionIfPresent(Long orgId) {
        TenantSubscription sub = subscriptionRepository
                .findTopByOrganizationIdOrderByCreatedAtDescIdDesc(orgId)
                .orElse(null);
        if (sub == null) {
            return null;
        }
        if (!sub.isEffectiveNow(Instant.now())) {
            if (sub.getStatus() == SubscriptionStatus.TRIALING || sub.getStatus() == SubscriptionStatus.ACTIVE) {
                sub.markExpired();
                subscriptionRepository.save(sub);
            }
            throw new BusinessException(ErrorCode.SUBSCRIPTION_EXPIRED,
                    "Organization subscription is " + sub.getStatus() + "; renew or upgrade plan to continue");
        }
        return sub;
    }

    private TenantSubscription getOrProvisionTrial(Long orgId) {
        return subscriptionRepository.findTopByOrganizationIdOrderByCreatedAtDescIdDesc(orgId)
                .orElseGet(() -> {
                    SubscriptionPlan trialPlan = planRepository.findWithFeaturesByCodeIgnoreCase("TRIAL")
                            .orElseThrow(() -> new BusinessException("TRIAL plan missing"));
                    Instant now = Instant.now();
                    Instant ends = now.plus(trialPlan.getTrialDays(), ChronoUnit.DAYS);
                    return subscriptionRepository.save(new TenantSubscription(
                            orgId, trialPlan.getId(), SubscriptionStatus.TRIALING, "MONTHLY",
                            ends, now, ends, "Auto-provisioned trial"));
                });
    }

    private UsageMetric syncUsage(Long orgId) {
        String ym = YearMonth.now(ZoneOffset.UTC).toString();
        UsageMetric metric = usageRepository.findByOrganizationIdAndPeriodYm(orgId, ym)
                .orElseGet(() -> new UsageMetric(orgId, ym));
        int users = (int) userRepository.countByOrganizationIdAndStatus(orgId, "ACTIVE");
        int warehouses = (int) warehouseRepository.countByOrganizationIdAndActiveTrue(orgId);
        metric.syncCounts(users, warehouses);
        return usageRepository.save(metric);
    }

    private SubscriptionPlan requirePlan(Long planId) {
        return planRepository.findWithFeaturesById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("SubscriptionPlan", planId));
    }
}
