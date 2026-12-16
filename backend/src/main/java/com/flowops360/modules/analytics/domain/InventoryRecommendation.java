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
@Table(name = "inventory_recommendations")
public class InventoryRecommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "warehouse_code", nullable = false, length = 40)
    private String warehouseCode;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "sku", nullable = false, length = 64)
    private String sku;

    @Column(name = "recommendation_type", nullable = false, length = 40)
    private String recommendationType;

    @Column(name = "avg_daily_demand", nullable = false, precision = 12, scale = 3)
    private BigDecimal avgDailyDemand = BigDecimal.ZERO;

    @Column(name = "estimated_days_to_depletion", precision = 10, scale = 1)
    private BigDecimal estimatedDaysToDepletion;

    @Column(name = "estimated_depletion_date")
    private LocalDate estimatedDepletionDate;

    @Column(name = "suggested_safety_stock", nullable = false)
    private int suggestedSafetyStock;

    @Column(name = "suggested_reorder_point", nullable = false)
    private int suggestedReorderPoint;

    @Column(name = "recommended_reorder_qty", nullable = false)
    private int recommendedReorderQty;

    @Column(name = "confidence", nullable = false, length = 24)
    private String confidence;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "OPEN";

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected InventoryRecommendation() {
    }

    public InventoryRecommendation(
            Long organizationId, Long warehouseId, String warehouseCode, Long productId, String sku,
            String recommendationType, BigDecimal avgDailyDemand, BigDecimal estimatedDaysToDepletion,
            LocalDate estimatedDepletionDate, int suggestedSafetyStock, int suggestedReorderPoint,
            int recommendedReorderQty, String confidence, String reason
    ) {
        this.organizationId = organizationId;
        this.warehouseId = warehouseId;
        this.warehouseCode = warehouseCode;
        this.productId = productId;
        this.sku = sku;
        this.recommendationType = recommendationType;
        this.avgDailyDemand = avgDailyDemand;
        this.estimatedDaysToDepletion = estimatedDaysToDepletion;
        this.estimatedDepletionDate = estimatedDepletionDate;
        this.suggestedSafetyStock = suggestedSafetyStock;
        this.suggestedReorderPoint = suggestedReorderPoint;
        this.recommendedReorderQty = recommendedReorderQty;
        this.confidence = confidence;
        this.reason = reason;
        this.status = "OPEN";
        this.createdAt = Instant.now();
    }

    public void markReviewed(String nextStatus, Long userId) {
        this.status = nextStatus;
        this.reviewedBy = userId;
        this.reviewedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getWarehouseId() { return warehouseId; }
    public String getWarehouseCode() { return warehouseCode; }
    public Long getProductId() { return productId; }
    public String getSku() { return sku; }
    public String getRecommendationType() { return recommendationType; }
    public BigDecimal getAvgDailyDemand() { return avgDailyDemand; }
    public BigDecimal getEstimatedDaysToDepletion() { return estimatedDaysToDepletion; }
    public LocalDate getEstimatedDepletionDate() { return estimatedDepletionDate; }
    public int getSuggestedSafetyStock() { return suggestedSafetyStock; }
    public int getSuggestedReorderPoint() { return suggestedReorderPoint; }
    public int getRecommendedReorderQty() { return recommendedReorderQty; }
    public String getConfidence() { return confidence; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Long getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
