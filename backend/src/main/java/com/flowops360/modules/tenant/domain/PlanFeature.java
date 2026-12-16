package com.flowops360.modules.tenant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "plan_features")
public class PlanFeature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private SubscriptionPlan plan;

    @Column(name = "feature_code", nullable = false, length = 64)
    private String featureCode;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    protected PlanFeature() {
    }

    public Long getId() { return id; }
    public SubscriptionPlan getPlan() { return plan; }
    public String getFeatureCode() { return featureCode; }
    public boolean isEnabled() { return enabled; }
}
