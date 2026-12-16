package com.flowops360.modules.tenant.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "tenant_subscriptions")
public class TenantSubscription extends BaseTenantEntity {

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private SubscriptionStatus status = SubscriptionStatus.TRIALING;

    @Column(name = "billing_cycle", nullable = false, length = 16)
    private String billingCycle = "MONTHLY";

    @Column(name = "trial_ends_at")
    private Instant trialEndsAt;

    @Column(name = "current_period_start", nullable = false)
    private Instant currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private Instant currentPeriodEnd;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "auto_renew", nullable = false)
    private boolean autoRenew = true;

    @Column(name = "version_notes", length = 255)
    private String versionNotes;

    protected TenantSubscription() {
    }

    public TenantSubscription(
            Long organizationId,
            Long planId,
            SubscriptionStatus status,
            String billingCycle,
            Instant trialEndsAt,
            Instant currentPeriodStart,
            Instant currentPeriodEnd,
            String versionNotes
    ) {
        setOrganizationId(organizationId);
        this.planId = planId;
        this.status = status;
        this.billingCycle = billingCycle;
        this.trialEndsAt = trialEndsAt;
        this.currentPeriodStart = currentPeriodStart;
        this.currentPeriodEnd = currentPeriodEnd;
        this.autoRenew = status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.TRIALING;
        this.versionNotes = versionNotes;
    }

    public void switchPlan(Long newPlanId, SubscriptionStatus nextStatus, String billingCycle,
                           Instant periodStart, Instant periodEnd, String notes) {
        this.planId = newPlanId;
        this.status = nextStatus;
        this.billingCycle = billingCycle;
        this.trialEndsAt = null;
        this.currentPeriodStart = periodStart;
        this.currentPeriodEnd = periodEnd;
        this.cancelledAt = null;
        this.autoRenew = true;
        this.versionNotes = notes;
    }

    public void cancel(String reason) {
        this.status = SubscriptionStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.autoRenew = false;
        this.versionNotes = reason;
    }

    public void markExpired() {
        this.status = SubscriptionStatus.EXPIRED;
        this.autoRenew = false;
    }

    public boolean isEffectiveNow(Instant now) {
        if (status == SubscriptionStatus.CANCELLED || status == SubscriptionStatus.EXPIRED || status == SubscriptionStatus.PAST_DUE) {
            return false;
        }
        if (status == SubscriptionStatus.TRIALING && trialEndsAt != null && now.isAfter(trialEndsAt)) {
            return false;
        }
        return !now.isAfter(currentPeriodEnd);
    }

    public Long getPlanId() { return planId; }
    public SubscriptionStatus getStatus() { return status; }
    public String getBillingCycle() { return billingCycle; }
    public Instant getTrialEndsAt() { return trialEndsAt; }
    public Instant getCurrentPeriodStart() { return currentPeriodStart; }
    public Instant getCurrentPeriodEnd() { return currentPeriodEnd; }
    public Instant getCancelledAt() { return cancelledAt; }
    public boolean isAutoRenew() { return autoRenew; }
    public String getVersionNotes() { return versionNotes; }
}
