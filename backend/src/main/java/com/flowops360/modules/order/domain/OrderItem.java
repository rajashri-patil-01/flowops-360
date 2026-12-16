package com.flowops360.modules.order.domain;

import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "warehouse_id")
    private Long warehouseId;

    @Column(name = "sku_snapshot", nullable = false, length = 64)
    private String skuSnapshot;

    @Column(name = "product_name_snapshot", nullable = false, length = 200)
    private String productNameSnapshot;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "allocated_quantity", nullable = false)
    private int allocatedQuantity = 0;

    @Column(name = "shipped_quantity", nullable = false)
    private int shippedQuantity = 0;

    @Column(name = "backordered_quantity", nullable = false)
    private int backorderedQuantity = 0;

    @Column(name = "unit_price", nullable = false, precision = 15, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected OrderItem() {
    }

    public OrderItem(Long organizationId, Order order, Long productId, Long warehouseId,
                     String skuSnapshot, String productNameSnapshot, int quantity,
                     BigDecimal unitPrice, BigDecimal discountAmount, BigDecimal taxRate) {
        this.organizationId = organizationId;
        this.order = order;
        this.productId = productId;
        this.warehouseId = warehouseId;
        this.skuSnapshot = skuSnapshot;
        this.productNameSnapshot = productNameSnapshot;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        recalculate(discountAmount, taxRate);
    }

    public void recalculate(BigDecimal discount, BigDecimal taxRate) {
        BigDecimal gross = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal safeDiscount = discount != null ? discount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        if (safeDiscount.compareTo(BigDecimal.ZERO) < 0 || safeDiscount.compareTo(gross) > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Item discount must be between 0 and gross line amount (" + gross + ")");
        }
        BigDecimal taxableBase = gross.subtract(safeDiscount);
        BigDecimal safeTaxRate = taxRate != null ? taxRate : BigDecimal.ZERO;
        this.discountAmount = safeDiscount;
        this.taxAmount = taxableBase.multiply(safeTaxRate).setScale(2, RoundingMode.HALF_UP);
        this.lineTotal = taxableBase.add(this.taxAmount).setScale(2, RoundingMode.HALF_UP);
    }

    public void markAllocated(int qty) {
        this.allocatedQuantity = qty;
    }

    public void addShippedQuantity(int delta) {
        this.shippedQuantity += delta;
    }

    public int getRemainingToShip() {
        return quantity - shippedQuantity;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getProductId() { return productId; }
    public Long getWarehouseId() { return warehouseId; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public int getQuantity() { return quantity; }
    public int getAllocatedQuantity() { return allocatedQuantity; }
    public int getShippedQuantity() { return shippedQuantity; }
    public int getBackorderedQuantity() { return backorderedQuantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
