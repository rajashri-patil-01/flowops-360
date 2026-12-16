package com.flowops360.modules.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "product_price_history")
public class ProductPriceHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "old_cost_price", precision = 15, scale = 4)
    private BigDecimal oldCostPrice;

    @Column(name = "new_cost_price", nullable = false, precision = 15, scale = 4)
    private BigDecimal newCostPrice;

    @Column(name = "old_selling_price", precision = 15, scale = 4)
    private BigDecimal oldSellingPrice;

    @Column(name = "new_selling_price", nullable = false, precision = 15, scale = 4)
    private BigDecimal newSellingPrice;

    @Column(name = "changed_by")
    private Long changedBy;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ProductPriceHistory() {
    }

    public ProductPriceHistory(Long organizationId, Long productId, BigDecimal oldCostPrice,
                               BigDecimal newCostPrice, BigDecimal oldSellingPrice,
                               BigDecimal newSellingPrice, Long changedBy, String reason) {
        this.organizationId = organizationId;
        this.productId = productId;
        this.oldCostPrice = oldCostPrice;
        this.newCostPrice = newCostPrice;
        this.oldSellingPrice = oldSellingPrice;
        this.newSellingPrice = newSellingPrice;
        this.changedBy = changedBy;
        this.reason = reason;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getProductId() { return productId; }
    public BigDecimal getOldCostPrice() { return oldCostPrice; }
    public BigDecimal getNewCostPrice() { return newCostPrice; }
    public BigDecimal getOldSellingPrice() { return oldSellingPrice; }
    public BigDecimal getNewSellingPrice() { return newSellingPrice; }
    public Long getChangedBy() { return changedBy; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
