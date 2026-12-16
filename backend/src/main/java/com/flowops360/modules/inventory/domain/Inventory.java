package com.flowops360.modules.inventory.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.InsufficientStockException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Per-warehouse SKU inventory aggregate.
 * Invariant: availableQuantity = onHandQuantity - reservedQuantity >= 0.
 * Damaged stock is tracked separately in damagedQuantity so damaged units are never reserved or oversold.
 */
@Entity
@Table(name = "inventory")
public class Inventory extends BaseTenantEntity {

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "on_hand_quantity", nullable = false)
    private int onHandQuantity = 0;

    @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity = 0;

    @Column(name = "damaged_quantity", nullable = false)
    private int damagedQuantity = 0;

    @Column(name = "reorder_level_override")
    private Integer reorderLevelOverride;

    protected Inventory() {
    }

    public Inventory(Long organizationId, Long warehouseId, Long productId, int initialOnHand, Integer reorderLevelOverride) {
        if (initialOnHand < 0) {
            throw new BusinessException("Initial stock quantity cannot be negative");
        }
        setOrganizationId(organizationId);
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.onHandQuantity = initialOnHand;
        this.reservedQuantity = 0;
        this.damagedQuantity = 0;
        this.reorderLevelOverride = reorderLevelOverride;
    }

    public int getAvailableQuantity() {
        return onHandQuantity - reservedQuantity;
    }

    public int getTotalPhysicalQuantity() {
        return onHandQuantity + damagedQuantity;
    }

    public void reserve(int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("Reservation quantity must be positive");
        }
        int available = getAvailableQuantity();
        if (available < quantity) {
            throw new InsufficientStockException(productId, warehouseId, quantity, available);
        }
        this.reservedQuantity += quantity;
    }

    public void release(int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("Release quantity must be positive");
        }
        if (this.reservedQuantity < quantity) {
            throw new BusinessException("Cannot release more stock than reserved (reserved="
                    + reservedQuantity + ", requested=" + quantity + ")");
        }
        this.reservedQuantity -= quantity;
    }

    public void deductReserved(int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("Deduction quantity must be positive");
        }
        if (this.reservedQuantity < quantity || this.onHandQuantity < quantity) {
            throw new BusinessException("Insufficient reserved/on-hand stock for fulfillment deduction");
        }
        this.reservedQuantity -= quantity;
        this.onHandQuantity -= quantity;
    }

    public void adjustSellable(int delta) {
        int nextOnHand = this.onHandQuantity + delta;
        if (nextOnHand < 0) {
            throw new BusinessException("Stock adjustment would result in negative total stock");
        }
        if (nextOnHand < this.reservedQuantity) {
            throw new BusinessException("Cannot reduce sellable stock below reserved quantity ("
                    + this.reservedQuantity + ")");
        }
        this.onHandQuantity = nextOnHand;
    }

    public void moveSellableToDamaged(int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("Damaged quantity must be positive");
        }
        if (getAvailableQuantity() < quantity) {
            throw new InsufficientStockException(productId, warehouseId, quantity, getAvailableQuantity());
        }
        this.onHandQuantity -= quantity;
        this.damagedQuantity += quantity;
    }

    public void adjustDamaged(int delta) {
        int nextDamaged = this.damagedQuantity + delta;
        if (nextDamaged < 0) {
            throw new BusinessException("Damaged stock cannot become negative");
        }
        this.damagedQuantity = nextDamaged;
    }

    public void setReorderLevelOverride(Integer reorderLevelOverride) {
        this.reorderLevelOverride = reorderLevelOverride;
    }

    public Long getWarehouseId() { return warehouseId; }
    public Long getProductId() { return productId; }
    public int getOnHandQuantity() { return onHandQuantity; }
    public int getReservedQuantity() { return reservedQuantity; }
    public int getDamagedQuantity() { return damagedQuantity; }
    public Integer getReorderLevelOverride() { return reorderLevelOverride; }
}
