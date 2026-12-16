package com.flowops360.modules.tenant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "usage_metrics")
public class UsageMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "period_ym", nullable = false, length = 7)
    private String periodYm;

    @Column(name = "active_users_count", nullable = false)
    private int activeUsersCount = 0;

    @Column(name = "warehouses_count", nullable = false)
    private int warehousesCount = 0;

    @Column(name = "orders_count", nullable = false)
    private int ordersCount = 0;

    @Column(name = "api_calls_count", nullable = false)
    private long apiCallsCount = 0L;

    @Column(name = "ai_calls_count", nullable = false)
    private long aiCallsCount = 0L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected UsageMetric() {
    }

    public UsageMetric(Long organizationId, String periodYm) {
        this.organizationId = organizationId;
        this.periodYm = periodYm;
        this.updatedAt = Instant.now();
    }

    public void syncCounts(int usersCount, int warehousesCount) {
        this.activeUsersCount = usersCount;
        this.warehousesCount = warehousesCount;
        this.updatedAt = Instant.now();
    }

    public void incrementOrders() {
        this.ordersCount += 1;
        this.updatedAt = Instant.now();
    }

    public void incrementAiCalls() {
        this.aiCallsCount += 1L;
        this.updatedAt = Instant.now();
    }

    public void incrementApiCalls() {
        this.apiCallsCount += 1L;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getPeriodYm() { return periodYm; }
    public int getActiveUsersCount() { return activeUsersCount; }
    public int getWarehousesCount() { return warehousesCount; }
    public int getOrdersCount() { return ordersCount; }
    public long getApiCallsCount() { return apiCallsCount; }
    public long getAiCallsCount() { return aiCallsCount; }
    public Instant getUpdatedAt() { return updatedAt; }
}
