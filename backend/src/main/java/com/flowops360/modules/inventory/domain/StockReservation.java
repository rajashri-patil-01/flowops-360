package com.flowops360.modules.inventory.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stock_reservations")
public class StockReservation extends BaseTenantEntity {

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "order_item_id", nullable = false)
    private Long orderItemId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "batch_id")
    private Long batchId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ReservationStatus status = ReservationStatus.ACTIVE;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected StockReservation() {
    }

    public StockReservation(Long organizationId, Long orderId, Long orderItemId, Long warehouseId,
                            Long productId, int quantity, Instant expiresAt) {
        setOrganizationId(organizationId);
        this.orderId = orderId;
        this.orderItemId = orderItemId;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.quantity = quantity;
        this.status = ReservationStatus.ACTIVE;
        this.expiresAt = expiresAt;
    }

    public void markReleased() { this.status = ReservationStatus.RELEASED; }
    public void markExpired() { this.status = ReservationStatus.EXPIRED; }
    public void markFulfilled() { this.status = ReservationStatus.FULFILLED; }
    public void markCommitted() { this.status = ReservationStatus.COMMITTED; this.expiresAt = null; }

    public void reduceQuantityForPartialFulfillment(int shippedQty) {
        if (shippedQty >= this.quantity) {
            // Preserve positive quantity for audit and chk_res_qty (> 0) while marking reservation fulfilled.
            this.status = ReservationStatus.FULFILLED;
        } else {
            this.quantity -= shippedQty;
        }
    }

    public Long getOrderId() { return orderId; }
    public Long getOrderItemId() { return orderItemId; }
    public Long getWarehouseId() { return warehouseId; }
    public Long getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public ReservationStatus getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
}
