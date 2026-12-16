package com.flowops360.modules.tenant.domain;

import com.flowops360.shared.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "monthly_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal monthlyPrice = BigDecimal.ZERO;

    @Column(name = "annual_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal annualPrice = BigDecimal.ZERO;

    @Column(name = "max_users", nullable = false)
    private int maxUsers;

    @Column(name = "max_warehouses", nullable = false)
    private int maxWarehouses;

    @Column(name = "max_monthly_orders", nullable = false)
    private int maxMonthlyOrders;

    @Column(name = "trial_days", nullable = false)
    private int trialDays = 14;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PlanFeature> features = new ArrayList<>();

    protected SubscriptionPlan() {
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getMonthlyPrice() { return monthlyPrice; }
    public BigDecimal getAnnualPrice() { return annualPrice; }
    public int getMaxUsers() { return maxUsers; }
    public int getMaxWarehouses() { return maxWarehouses; }
    public int getMaxMonthlyOrders() { return maxMonthlyOrders; }
    public int getTrialDays() { return trialDays; }
    public boolean isActive() { return active; }
    public List<PlanFeature> getFeatures() { return features; }
}
