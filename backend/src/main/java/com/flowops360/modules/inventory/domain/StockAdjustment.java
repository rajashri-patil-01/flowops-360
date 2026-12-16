package com.flowops360.modules.inventory.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stock_adjustments")
public class StockAdjustment extends BaseTenantEntity {

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "batch_id")
    private Long batchId;

    @Column(name = "quantity_delta", nullable = false)
    private int quantityDelta;

    @Column(name = "reason_code", nullable = false, length = 48)
    private String reasonCode;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "PENDING_APPROVAL";

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    protected StockAdjustment() {
    }

    public StockAdjustment(Long organizationId, Long warehouseId, Long productId, int quantityDelta,
                           String reasonCode, String notes, Long requestedBy) {
        setOrganizationId(organizationId);
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.quantityDelta = quantityDelta;
        this.reasonCode = reasonCode;
        this.notes = notes;
        this.requestedBy = requestedBy;
        this.status = "PENDING_APPROVAL";
    }

    public void approve(Long approverUserId) {
        this.status = "APPROVED";
        this.approvedBy = approverUserId;
        this.approvedAt = Instant.now();
    }

    public void reject(Long approverUserId, String rejectionNotes) {
        this.status = "REJECTED";
        this.approvedBy = approverUserId;
        this.approvedAt = Instant.now();
        if (rejectionNotes != null && !rejectionNotes.isBlank()) {
            this.notes = rejectionNotes;
        }
    }

    public Long getWarehouseId() { return warehouseId; }
    public Long getProductId() { return productId; }
    public int getQuantityDelta() { return quantityDelta; }
    public String getReasonCode() { return reasonCode; }
    public String getNotes() { return notes; }
    public String getStatus() { return status; }
    public Long getRequestedBy() { return requestedBy; }
    public Long getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
}
