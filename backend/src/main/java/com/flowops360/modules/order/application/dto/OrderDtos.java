package com.flowops360.modules.order.application.dto;

import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.order.domain.OrderStatusHistory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemInput(
            @NotNull Long productId,
            @NotNull Long warehouseId,
            @Min(1) int quantity,
            @DecimalMin("0.00") BigDecimal discountAmount
    ) {
    }

    public record CreateOrderRequest(
            @NotNull Long customerId,
            @Size(max = 3) String currency,
            @DecimalMin("0.00") BigDecimal orderDiscountAmount,
            String shippingAddressJson,
            @Size(max = 500) String notes,
            @NotEmpty @Valid List<OrderItemInput> items
    ) {
    }

    public record CancelOrderRequest(
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record ReturnOrderRequest(
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record FulfillmentLineRequest(
            @NotNull Long orderItemId,
            @Min(1) int quantityToShip
    ) {
    }

    public record FulfillOrderRequest(
            @NotEmpty @Valid List<FulfillmentLineRequest> lines,
            @Size(max = 255) String notes
    ) {
    }

    public record OrderItemResponse(
            Long id,
            Long productId,
            Long warehouseId,
            String sku,
            String productName,
            int quantity,
            int allocatedQuantity,
            int shippedQuantity,
            int remainingToShip,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
        public static OrderItemResponse from(OrderItem item) {
            return new OrderItemResponse(
                    item.getId(),
                    item.getProductId(),
                    item.getWarehouseId(),
                    item.getSkuSnapshot(),
                    item.getProductNameSnapshot(),
                    item.getQuantity(),
                    item.getAllocatedQuantity(),
                    item.getShippedQuantity(),
                    item.getRemainingToShip(),
                    item.getUnitPrice(),
                    item.getDiscountAmount(),
                    item.getTaxAmount(),
                    item.getLineTotal()
            );
        }
    }

    public record OrderResponse(
            Long id,
            Long organizationId,
            Long customerId,
            String customerName,
            String orderNumber,
            OrderStatus status,
            String paymentStatus,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String notes,
            Instant expiresAt,
            Instant confirmedAt,
            Instant cancelledAt,
            Instant createdAt,
            List<OrderItemResponse> items
    ) {
        public static OrderResponse from(Order order, String customerName, boolean includeItems) {
            return new OrderResponse(
                    order.getId(),
                    order.getOrganizationId(),
                    order.getCustomerId(),
                    customerName,
                    order.getOrderNumber(),
                    order.getStatus(),
                    order.getPaymentStatus(),
                    order.getCurrency(),
                    order.getSubtotalAmount(),
                    order.getDiscountAmount(),
                    order.getTaxAmount(),
                    order.getTotalAmount(),
                    order.getNotes(),
                    order.getExpiresAt(),
                    order.getConfirmedAt(),
                    order.getCancelledAt(),
                    order.getCreatedAt(),
                    includeItems ? order.getItems().stream().map(OrderItemResponse::from).toList() : List.of()
            );
        }
    }

    public record OrderStatusHistoryResponse(
            Long id,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            String reason,
            Long changedBy,
            Instant createdAt
    ) {
        public static OrderStatusHistoryResponse from(OrderStatusHistory h) {
            return new OrderStatusHistoryResponse(
                    h.getId(),
                    h.getFromStatus(),
                    h.getToStatus(),
                    h.getReason(),
                    h.getChangedBy(),
                    h.getCreatedAt()
            );
        }
    }
}
