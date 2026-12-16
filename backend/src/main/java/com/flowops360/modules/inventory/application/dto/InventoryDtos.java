package com.flowops360.modules.inventory.application.dto;

import com.flowops360.modules.inventory.domain.MovementType;
import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.StockAdjustment;
import com.flowops360.modules.inventory.domain.StockMovement;
import com.flowops360.modules.inventory.domain.StockReservation;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public enum AdjustmentMode {
        SELLABLE_DELTA,
        MARK_DAMAGED,
        WRITE_OFF_DAMAGED
    }

    public record InboundStockRequest(
            @NotNull Long warehouseId,
            @NotNull Long productId,
            @Min(1) int quantity,
            @Min(0) Integer reorderLevelOverride,
            @Size(max = 255) String reason
    ) {
    }

    public record StockAdjustmentRequest(
            @NotNull Long warehouseId,
            @NotNull Long productId,
            @NotNull AdjustmentMode mode,
            int quantityDelta,
            @NotBlank @Size(max = 48) String reasonCode,
            @Size(max = 500) String notes,
            boolean autoApprove
    ) {
    }

    public record RejectAdjustmentRequest(
            @NotBlank @Size(max = 500) String notes
    ) {
    }

    public record StockTransferRequest(
            @NotNull Long sourceWarehouseId,
            @NotNull Long targetWarehouseId,
            @NotNull Long productId,
            @Min(1) int quantity,
            @Size(max = 255) String reason
    ) {
    }

    public record ReservationItemRequest(
            Long orderItemId,
            @NotNull Long warehouseId,
            @NotNull Long productId,
            @Min(1) int quantity
    ) {
    }

    public record InventoryResponse(
            Long id,
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            Long productId,
            String sku,
            String productName,
            int totalStock,
            int reservedStock,
            int availableStock,
            int damagedStock,
            int effectiveReorderLevel,
            boolean lowStock,
            Instant updatedAt
    ) {
    }

    public record LowStockAlertResponse(
            Long inventoryId,
            Long warehouseId,
            String warehouseCode,
            Long productId,
            String sku,
            String productName,
            int availableStock,
            int reorderLevel
    ) {
    }

    public record StockMovementResponse(
            Long id,
            Long warehouseId,
            String warehouseCode,
            Long productId,
            String sku,
            MovementType movementType,
            int quantityDelta,
            int balanceAfter,
            String referenceType,
            Long referenceId,
            String reason,
            Long actorUserId,
            Instant createdAt
    ) {
        public static StockMovementResponse from(StockMovement m, String warehouseCode, String sku) {
            return new StockMovementResponse(
                    m.getId(),
                    m.getWarehouseId(),
                    warehouseCode,
                    m.getProductId(),
                    sku,
                    m.getMovementType(),
                    m.getQuantityDelta(),
                    m.getBalanceAfter(),
                    m.getReferenceType(),
                    m.getReferenceId(),
                    m.getReason(),
                    m.getActorUserId(),
                    m.getCreatedAt()
            );
        }
    }

    public record StockReservationResponse(
            Long id,
            Long orderId,
            Long orderItemId,
            Long warehouseId,
            Long productId,
            int quantity,
            ReservationStatus status,
            Instant expiresAt
    ) {
        public static StockReservationResponse from(StockReservation r) {
            return new StockReservationResponse(
                    r.getId(),
                    r.getOrderId(),
                    r.getOrderItemId(),
                    r.getWarehouseId(),
                    r.getProductId(),
                    r.getQuantity(),
                    r.getStatus(),
                    r.getExpiresAt()
            );
        }
    }

    public record StockAdjustmentResponse(
            Long id,
            Long warehouseId,
            Long productId,
            int quantityDelta,
            String reasonCode,
            String notes,
            String status,
            Long requestedBy,
            Long approvedBy,
            Instant approvedAt,
            Instant createdAt
    ) {
        public static StockAdjustmentResponse from(StockAdjustment a) {
            return new StockAdjustmentResponse(
                    a.getId(),
                    a.getWarehouseId(),
                    a.getProductId(),
                    a.getQuantityDelta(),
                    a.getReasonCode(),
                    a.getNotes(),
                    a.getStatus(),
                    a.getRequestedBy(),
                    a.getApprovedBy(),
                    a.getApprovedAt(),
                    a.getCreatedAt()
            );
        }
    }
}
