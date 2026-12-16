package com.flowops360.modules.catalog.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class Product extends BaseTenantEntity {

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "sku", nullable = false, length = 64)
    private String sku;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "cost_price", nullable = false, precision = 15, scale = 4)
    private BigDecimal costPrice;

    @Column(name = "selling_price", nullable = false, precision = 15, scale = 4)
    private BigDecimal sellingPrice;

    @Column(name = "tax_rate", nullable = false, precision = 6, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "unit_of_measure", nullable = false, length = 24)
    private String unitOfMeasure = "UNIT";

    @Column(name = "reorder_level", nullable = false)
    private int reorderLevel = 10;

    @Column(name = "track_batches", nullable = false)
    private boolean trackBatches = false;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    protected Product() {
    }

    public Product(Long organizationId, String sku, String name, BigDecimal costPrice, BigDecimal sellingPrice,
                   BigDecimal taxRate, int reorderLevel) {
        setOrganizationId(organizationId);
        this.sku = sku;
        this.name = name;
        this.costPrice = costPrice;
        this.sellingPrice = sellingPrice;
        this.taxRate = taxRate != null ? taxRate : BigDecimal.ZERO;
        this.reorderLevel = reorderLevel;
        this.active = true;
    }

    public void updateDetails(Long categoryId, String name, String description, BigDecimal costPrice,
                              BigDecimal sellingPrice, BigDecimal taxRate, String unitOfMeasure,
                              int reorderLevel, boolean active) {
        this.categoryId = categoryId;
        this.name = name;
        this.description = description;
        this.costPrice = costPrice;
        this.sellingPrice = sellingPrice;
        this.taxRate = taxRate != null ? taxRate : BigDecimal.ZERO;
        if (unitOfMeasure != null && !unitOfMeasure.isBlank()) {
            this.unitOfMeasure = unitOfMeasure.trim().toUpperCase();
        }
        this.reorderLevel = reorderLevel;
        this.active = active;
    }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getCostPrice() { return costPrice; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public BigDecimal getTaxRate() { return taxRate; }
    public String getUnitOfMeasure() { return unitOfMeasure; }
    public int getReorderLevel() { return reorderLevel; }
    public boolean isTrackBatches() { return trackBatches; }
    public boolean isActive() { return active; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}
