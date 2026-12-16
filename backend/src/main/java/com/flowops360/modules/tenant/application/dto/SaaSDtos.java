package com.flowops360.modules.tenant.application.dto;

import com.flowops360.modules.tenant.domain.BillingRecord;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.domain.PlanFeature;
import com.flowops360.modules.tenant.domain.SubscriptionPlan;
import com.flowops360.modules.tenant.domain.SubscriptionStatus;
import com.flowops360.modules.tenant.domain.TenantConfiguration;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import com.flowops360.modules.tenant.domain.UsageMetric;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SaaSDtos {

    private SaaSDtos() {
    }

    public record SwitchPlanRequest(
            @NotBlank @Size(max = 40) String planCode,
            @NotBlank String billingCycle // MONTHLY or ANNUAL
    ) {
    }

    public record CancelSubscriptionRequest(
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record UpdateOrganizationProfileRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 64) String taxId,
            @NotBlank @Email String contactEmail,
            @NotBlank @Size(min = 3, max = 3) String baseCurrency,
            @NotBlank @Size(max = 64) String timezone
    ) {
    }

    public record UpdateTenantConfigurationRequest(
            @Min(5) @Max(1440) int reservationTtlMinutes,
            @Min(5) @Max(2880) int orderExpiryMinutes,
            @NotNull @DecimalMin("0.00") BigDecimal defaultTaxRate,
            boolean allowBackorders,
            boolean autoSplitWarehouses,
            @NotBlank @Size(max = 16) String invoicePrefix
    ) {
    }

    public record PlanResponse(
            Long id,
            String code,
            String name,
            String description,
            BigDecimal monthlyPrice,
            BigDecimal annualPrice,
            int maxUsers,
            int maxWarehouses,
            int maxMonthlyOrders,
            int trialDays,
            List<String> enabledFeatures
    ) {
        public static PlanResponse from(SubscriptionPlan p) {
            List<String> features = p.getFeatures().stream()
                    .filter(PlanFeature::isEnabled)
                    .map(PlanFeature::getFeatureCode)
                    .sorted()
                    .toList();
            return new PlanResponse(
                    p.getId(), p.getCode(), p.getName(), p.getDescription(),
                    p.getMonthlyPrice(), p.getAnnualPrice(), p.getMaxUsers(),
                    p.getMaxWarehouses(), p.getMaxMonthlyOrders(), p.getTrialDays(), features
            );
        }
    }

    public record UsageSummaryResponse(
            String periodYm,
            int activeUsersCount,
            int maxUsers,
            int warehousesCount,
            int maxWarehouses,
            int ordersCount,
            int maxMonthlyOrders,
            long aiCallsCount,
            long apiCallsCount
    ) {
    }

    public record SubscriptionResponse(
            Long id,
            Long organizationId,
            PlanResponse plan,
            SubscriptionStatus status,
            String billingCycle,
            Instant trialEndsAt,
            Instant currentPeriodStart,
            Instant currentPeriodEnd,
            Instant cancelledAt,
            boolean autoRenew,
            boolean effective,
            UsageSummaryResponse usage
    ) {
        public static SubscriptionResponse from(
                TenantSubscription sub, SubscriptionPlan plan, UsageMetric usage, Instant now) {
            return new SubscriptionResponse(
                    sub.getId(),
                    sub.getOrganizationId(),
                    PlanResponse.from(plan),
                    sub.getStatus(),
                    sub.getBillingCycle(),
                    sub.getTrialEndsAt(),
                    sub.getCurrentPeriodStart(),
                    sub.getCurrentPeriodEnd(),
                    sub.getCancelledAt(),
                    sub.isAutoRenew(),
                    sub.isEffectiveNow(now),
                    new UsageSummaryResponse(
                            usage.getPeriodYm(),
                            usage.getActiveUsersCount(),
                            plan.getMaxUsers(),
                            usage.getWarehousesCount(),
                            plan.getMaxWarehouses(),
                            usage.getOrdersCount(),
                            plan.getMaxMonthlyOrders(),
                            usage.getAiCallsCount(),
                            usage.getApiCallsCount()
                    )
            );
        }
    }

    public record BillingRecordResponse(
            Long id,
            Long organizationId,
            Long subscriptionId,
            String invoiceReference,
            BigDecimal amount,
            String currency,
            String status,
            String billingProvider,
            String description,
            Instant billedAt,
            Instant paidAt
    ) {
        public static BillingRecordResponse from(BillingRecord b) {
            return new BillingRecordResponse(
                    b.getId(), b.getOrganizationId(), b.getSubscriptionId(),
                    b.getInvoiceReference(), b.getAmount(), b.getCurrency(),
                    b.getStatus(), b.getBillingProvider(), b.getDescription(),
                    b.getBilledAt(), b.getPaidAt()
            );
        }
    }

    public record OrganizationOverviewResponse(
            Long id,
            String code,
            String name,
            String taxId,
            String contactEmail,
            String baseCurrency,
            String timezone,
            String status,
            TenantConfigDto configuration,
            SubscriptionResponse subscription
    ) {
        public static OrganizationOverviewResponse from(
                Organization o, TenantConfiguration cfg, SubscriptionResponse sub) {
            return new OrganizationOverviewResponse(
                    o.getId(), o.getCode(), o.getName(), o.getTaxId(),
                    o.getContactEmail(), o.getBaseCurrency(), o.getTimezone(), o.getStatus(),
                    TenantConfigDto.from(cfg), sub
            );
        }
    }

    public record TenantConfigDto(
            int reservationTtlMinutes,
            int orderExpiryMinutes,
            BigDecimal defaultTaxRate,
            boolean allowBackorders,
            boolean autoSplitWarehouses,
            String invoicePrefix
    ) {
        public static TenantConfigDto from(TenantConfiguration c) {
            return new TenantConfigDto(
                    c.getReservationTtlMinutes(),
                    c.getOrderExpiryMinutes(),
                    c.getDefaultTaxRate(),
                    c.isAllowBackorders(),
                    c.isAutoSplitWarehouses(),
                    c.getInvoicePrefix()
            );
        }
    }

    public record PlatformOrgSummaryResponse(
            Long organizationId,
            String code,
            String name,
            String contactEmail,
            String status,
            String planCode,
            String subscriptionStatus,
            int activeUsersCount,
            int warehousesCount,
            int monthlyOrdersCount,
            Instant createdAt
    ) {
    }
}
