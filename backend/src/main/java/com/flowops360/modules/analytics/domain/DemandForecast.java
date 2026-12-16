package com.flowops360.modules.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "demand_forecasts")
public class DemandForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "model_version_id", nullable = false)
    private Long modelVersionId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "sku", nullable = false, length = 64)
    private String sku;

    @Column(name = "frequency", nullable = false, length = 24)
    private String frequency;

    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "predicted_quantity", nullable = false, precision = 14, scale = 2)
    private BigDecimal predictedQuantity;

    @Column(name = "lower_bound", nullable = false, precision = 14, scale = 2)
    private BigDecimal lowerBound;

    @Column(name = "upper_bound", nullable = false, precision = 14, scale = 2)
    private BigDecimal upperBound;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected DemandForecast() {
    }

    public DemandForecast(
            Long organizationId, Long modelVersionId, Long productId, String sku,
            String frequency, int horizonDays, LocalDate periodStart, LocalDate periodEnd,
            BigDecimal predictedQuantity, BigDecimal lowerBound, BigDecimal upperBound
    ) {
        this.organizationId = organizationId;
        this.modelVersionId = modelVersionId;
        this.productId = productId;
        this.sku = sku;
        this.frequency = frequency;
        this.horizonDays = horizonDays;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.predictedQuantity = predictedQuantity;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getModelVersionId() { return modelVersionId; }
    public Long getProductId() { return productId; }
    public String getSku() { return sku; }
    public String getFrequency() { return frequency; }
    public int getHorizonDays() { return horizonDays; }
    public LocalDate getPeriodStart() { return periodStart; }
    public LocalDate getPeriodEnd() { return periodEnd; }
    public BigDecimal getPredictedQuantity() { return predictedQuantity; }
    public BigDecimal getLowerBound() { return lowerBound; }
    public BigDecimal getUpperBound() { return upperBound; }
    public Instant getCreatedAt() { return createdAt; }
}
