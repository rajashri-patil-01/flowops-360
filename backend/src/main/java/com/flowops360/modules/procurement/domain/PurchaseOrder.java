package com.flowops360.modules.procurement.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder extends BaseTenantEntity {

    @Column(name = "po_number", nullable = false, length = 64)
    private String poNumber;

    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "unit_cost", nullable = false, precision = 15, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "total_cost", nullable = false, precision = 15, scale = 4)
    private BigDecimal totalCost;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "ORDERED";

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Column(name = "received_at")
    private Instant receivedAt;

    protected PurchaseOrder() {
    }

    public PurchaseOrder(Long organizationId, String poNumber, Long supplierId, Long warehouseId,
                         Long productId, int quantity, BigDecimal unitCost,
                         LocalDate expectedDate, String notes) {
        setOrganizationId(organizationId);
        this.poNumber = poNumber;
        this.supplierId = supplierId;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.totalCost = unitCost.multiply(BigDecimal.valueOf(quantity));
        this.status = "ORDERED";
        this.expectedDate = expectedDate;
        this.notes = notes;
    }

    public void markReceived() {
        this.status = "RECEIVED";
        this.receivedAt = Instant.now();
    }

    public void markCancelled() {
        this.status = "CANCELLED";
    }

    public String getPoNumber() { return poNumber; }
    public Long getSupplierId() { return supplierId; }
    public Long getWarehouseId() { return warehouseId; }
    public Long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public BigDecimal getTotalCost() { return totalCost; }
    public String getStatus() { return status; }
    public String getNotes() { return notes; }
    public LocalDate getExpectedDate() { return expectedDate; }
    public Instant getReceivedAt() { return receivedAt; }
}
