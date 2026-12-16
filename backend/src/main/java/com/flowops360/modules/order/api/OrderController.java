package com.flowops360.modules.order.api;

import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.CancelOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.FulfillOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderStatusHistoryResponse;
import com.flowops360.modules.order.application.dto.OrderDtos.ReturnOrderRequest;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders", description = "Order lifecycle, atomic stock reservation, partial fulfillment & timeline")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ORDER:CREATE')")
    @Operation(summary = "Create a new DRAFT order (idempotent via Idempotency-Key header)")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.createOrder(requireOrgId(), idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Order created", created));
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAuthority('ORDER:MODIFY')")
    @Operation(summary = "Add an item to a DRAFT order")
    public ApiResponse<OrderResponse> addItem(
            @PathVariable Long id,
            @Valid @RequestBody OrderItemInput item) {
        return ApiResponse.ok("Order item added", orderService.addOrderItem(requireOrgId(), id, item));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasAuthority('ORDER:MODIFY')")
    @Operation(summary = "Remove an item from a DRAFT order")
    public ApiResponse<OrderResponse> removeItem(@PathVariable Long id, @PathVariable Long itemId) {
        return ApiResponse.ok("Order item removed", orderService.removeOrderItem(requireOrgId(), id, itemId));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('ORDER:CONFIRM')")
    @Operation(summary = "Confirm order and atomically reserve inventory")
    public ApiResponse<OrderResponse> confirmOrder(@PathVariable Long id) {
        return ApiResponse.ok("Order confirmed and stock reserved", orderService.confirmOrder(requireOrgId(), id));
    }

    @PostMapping("/{id}/process")
    @PreAuthorize("hasAuthority('ORDER:CONFIRM')")
    @Operation(summary = "Move confirmed order into PROCESSING")
    public ApiResponse<OrderResponse> startProcessing(@PathVariable Long id) {
        return ApiResponse.ok("Order moved to processing", orderService.startProcessing(requireOrgId(), id));
    }

    @PostMapping("/{id}/fulfill")
    @PreAuthorize("hasAuthority('SHIPMENT:CREATE')")
    @Operation(summary = "Record partial or full fulfillment shipment and deduct reserved stock")
    public ApiResponse<OrderResponse> fulfillOrder(
            @PathVariable Long id,
            @Valid @RequestBody FulfillOrderRequest request) {
        return ApiResponse.ok("Fulfillment recorded", orderService.recordFulfillment(requireOrgId(), id, request));
    }

    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasAuthority('SHIPMENT:UPDATE')")
    @Operation(summary = "Mark shipped order as DELIVERED")
    public ApiResponse<OrderResponse> deliverOrder(@PathVariable Long id) {
        return ApiResponse.ok("Order marked as delivered", orderService.markDelivered(requireOrgId(), id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('ORDER:CANCEL')")
    @Operation(summary = "Cancel unshipped order and release reserved stock")
    public ApiResponse<OrderResponse> cancelOrder(
            @PathVariable Long id,
            @Valid @RequestBody CancelOrderRequest request) {
        return ApiResponse.ok("Order cancelled", orderService.cancelOrder(requireOrgId(), id, request.reason()));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAuthority('RETURN:APPROVE')")
    @Operation(summary = "Mark delivered order as RETURNED via validated return workflow")
    public ApiResponse<OrderResponse> returnOrder(
            @PathVariable Long id,
            @Valid @RequestBody ReturnOrderRequest request) {
        return ApiResponse.ok("Order marked as returned", orderService.markReturned(requireOrgId(), id, request.reason()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ORDER:READ')")
    @Operation(summary = "Get order details and line items")
    public ApiResponse<OrderResponse> getOrder(@PathVariable Long id) {
        return ApiResponse.ok(orderService.getOrder(requireOrgId(), id));
    }

    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAuthority('ORDER:READ')")
    @Operation(summary = "Get immutable order status history timeline")
    public ApiResponse<List<OrderStatusHistoryResponse>> getTimeline(@PathVariable Long id) {
        return ApiResponse.ok(orderService.getOrderTimeline(requireOrgId(), id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ORDER:READ')")
    @Operation(summary = "Search and paginate orders")
    public ApiResponse<PageResponse<OrderResponse>> listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(orderService.searchOrders(
                requireOrgId(), status, customerId, search, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
