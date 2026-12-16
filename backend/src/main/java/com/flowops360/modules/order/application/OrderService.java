package com.flowops360.modules.order.application;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.ReservationItemRequest;
import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.FulfillOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.FulfillmentLineRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderStatusHistoryResponse;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.order.domain.OrderStatusHistory;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.modules.order.infrastructure.OrderStatusHistoryRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.idempotency.IdempotencyService;
import com.flowops360.shared.infrastructure.observability.FlowOpsMetrics;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryService inventoryService;
    private final IdempotencyService idempotencyService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final SubscriptionService subscriptionService;
    private final int reservationTtlMinutes;
    private FlowOpsMetrics metrics;
    private OrganizationRepository organizationRepository;

    public OrderService(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository historyRepository,
            CustomerRepository customerRepository,
            ProductRepository productRepository,
            WarehouseRepository warehouseRepository,
            InventoryService inventoryService,
            IdempotencyService idempotencyService,
            AuditService auditService,
            OutboxService outboxService,
            SubscriptionService subscriptionService,
            @Value("${flowops.inventory.default-reservation-ttl-minutes:30}") int reservationTtlMinutes
    ) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
        this.inventoryService = inventoryService;
        this.idempotencyService = idempotencyService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.subscriptionService = subscriptionService;
        this.reservationTtlMinutes = reservationTtlMinutes;
    }

    @Autowired(required = false)
    public void setMetrics(FlowOpsMetrics metrics) {
        this.metrics = metrics;
    }

    @Autowired(required = false)
    public void setOrganizationRepository(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Transactional
    public OrderResponse createOrder(Long orgId, String idempotencyKey, CreateOrderRequest request) {
        return idempotencyService.executeIdempotent(
                orgId,
                idempotencyKey,
                "POST",
                "/api/v1/orders",
                request,
                OrderResponse.class,
                () -> createOrderInternal(orgId, idempotencyKey, request)
        );
    }

    private OrderResponse createOrderInternal(Long orgId, String idempotencyKey, CreateOrderRequest request) {
        subscriptionService.enforceAndTrackMonthlyOrder(orgId);
        Customer customer = customerRepository.findByIdAndOrganizationId(request.customerId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", request.customerId()));
        if (!"ACTIVE".equalsIgnoreCase(customer.getStatus())) {
            throw new BusinessException("Cannot create orders for an inactive customer: " + customer.getCustomerCode());
        }

        String orderNumber = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String currency = request.currency() != null && !request.currency().isBlank()
                ? request.currency().trim().toUpperCase()
                : (organizationRepository != null
                        ? organizationRepository.findById(orgId).map(Organization::getBaseCurrency).orElse("INR")
                        : "INR");
        Order order = new Order(orgId, customer.getId(), orderNumber, currency,
                request.shippingAddressJson(), request.notes());
        order.setIdempotencyKey(idempotencyKey);

        for (OrderItemInput line : request.items()) {
            order.getItems().add(buildOrderItem(orgId, order, line));
        }
        order.recalculateTotals(request.orderDiscountAmount());
        Order saved = orderRepository.save(order);

        recordStatusHistory(orgId, saved.getId(), null, OrderStatus.DRAFT, "Order created");
        auditService.record("ORDER_CREATED", "ORDER", saved.getId(), null,
                Map.of("orderNumber", saved.getOrderNumber(), "totalAmount", saved.getTotalAmount()));
        outboxService.publish(orgId, "ORDER", saved.getId(), "OrderCreated", "order.created",
                Map.of("orderId", saved.getId(), "orderNumber", saved.getOrderNumber(),
                        "totalAmount", saved.getTotalAmount()));
        if (metrics != null) {
            metrics.recordOrderCreated();
        }

        return OrderResponse.from(saved, customer.getFullName(), true);
    }

    @Transactional
    public OrderResponse addOrderItem(Long orgId, Long orderId, OrderItemInput line) {
        Order order = requireOrderWithItems(orgId, orderId);
        OrderItem newItem = buildOrderItem(orgId, order, line);
        order.addItem(newItem);
        Order saved = orderRepository.save(order);
        auditService.record("ORDER_ITEM_ADDED", "ORDER", saved.getId(), null,
                Map.of("productId", line.productId(), "quantity", line.quantity(),
                        "totalAmount", saved.getTotalAmount()));
        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    @Transactional
    public OrderResponse removeOrderItem(Long orgId, Long orderId, Long itemId) {
        Order order = requireOrderWithItems(orgId, orderId);
        if (order.getItems().size() <= 1) {
            throw new BusinessException("An order must contain at least one item");
        }
        order.removeItem(itemId);
        Order saved = orderRepository.save(order);
        auditService.record("ORDER_ITEM_REMOVED", "ORDER", saved.getId(), null,
                Map.of("removedItemId", itemId, "totalAmount", saved.getTotalAmount()));
        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    /**
     * Confirms a DRAFT order and atomically reserves stock across target warehouses.
     * Any insufficient stock throws InsufficientStockException and rolls back the entire transaction.
     */
    @Transactional
    public OrderResponse confirmOrder(Long orgId, Long orderId) {
        Order order = requireOrderWithItems(orgId, orderId);
        if (order.getItems().isEmpty()) {
            throw new BusinessException("Cannot confirm an empty order");
        }

        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.CONFIRMED);
        order.setExpiresAt(Instant.now().plus(Duration.ofMinutes(reservationTtlMinutes)));

        List<ReservationItemRequest> reservationItems = order.getItems().stream()
                .map(i -> new ReservationItemRequest(i.getId(), i.getWarehouseId(), i.getProductId(), i.getQuantity()))
                .toList();

        inventoryService.reserveStockForOrder(orgId, order.getId(), reservationItems, reservationTtlMinutes);

        order.getItems().forEach(i -> i.markAllocated(i.getQuantity()));
        Order saved = orderRepository.save(order);

        recordStatusHistory(orgId, saved.getId(), previous, OrderStatus.CONFIRMED,
                "Order confirmed and inventory reserved");
        auditService.record("ORDER_CONFIRMED", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", OrderStatus.CONFIRMED.name()));
        outboxService.publish(orgId, "ORDER", saved.getId(), "OrderConfirmed", "order.confirmed",
                Map.of("orderId", saved.getId(), "orderNumber", saved.getOrderNumber()));

        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    @Transactional
    public OrderResponse startProcessing(Long orgId, Long orderId) {
        Order order = requireOrderWithItems(orgId, orderId);
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.PROCESSING);
        Order saved = orderRepository.save(order);

        recordStatusHistory(orgId, saved.getId(), previous, OrderStatus.PROCESSING, "Order moved to warehouse processing");
        auditService.record("ORDER_PROCESSING", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", OrderStatus.PROCESSING.name()));
        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    /**
     * Supports partial or full fulfillment of order items, deducting reserved stock atomically.
     */
    @Transactional
    public OrderResponse recordFulfillment(Long orgId, Long orderId, FulfillOrderRequest request) {
        Order order = requireOrderWithItems(orgId, orderId);
        if (order.getStatus() != OrderStatus.PROCESSING && order.getStatus() != OrderStatus.PARTIALLY_SHIPPED) {
            throw new BusinessException("Order must be in PROCESSING or PARTIALLY_SHIPPED status to ship items");
        }

        Map<Long, OrderItem> itemMap = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));

        for (FulfillmentLineRequest line : request.lines()) {
            OrderItem item = itemMap.get(line.orderItemId());
            if (item == null) {
                throw new ResourceNotFoundException("OrderItem", line.orderItemId());
            }
            if (line.quantityToShip() > item.getRemainingToShip()) {
                throw new BusinessException("Cannot ship " + line.quantityToShip() + " units for item "
                        + item.getId() + " (remaining=" + item.getRemainingToShip() + ")");
            }
            inventoryService.deductReservedStockForFulfillment(
                    orgId, order.getId(), item.getId(), item.getWarehouseId(), item.getProductId(),
                    line.quantityToShip());
            item.addShippedQuantity(line.quantityToShip());
        }

        boolean allShipped = order.getItems().stream().allMatch(i -> i.getRemainingToShip() == 0);
        OrderStatus previous = order.getStatus();
        OrderStatus nextStatus = allShipped ? OrderStatus.SHIPPED : OrderStatus.PARTIALLY_SHIPPED;
        order.transitionTo(nextStatus);
        Order saved = orderRepository.save(order);

        String reason = request.notes() != null && !request.notes().isBlank()
                ? request.notes().trim()
                : (allShipped ? "All order items shipped" : "Partial shipment dispatched");
        recordStatusHistory(orgId, saved.getId(), previous, nextStatus, reason);
        auditService.record("ORDER_SHIPMENT_RECORDED", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", nextStatus.name()));
        outboxService.publish(orgId, "ORDER", saved.getId(), "ShipmentCreated", "fulfillment.shipment_created",
                Map.of("orderId", saved.getId(), "status", nextStatus.name()));

        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    @Transactional
    public OrderResponse markDelivered(Long orgId, Long orderId) {
        Order order = requireOrderWithItems(orgId, orderId);
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.DELIVERED);
        Order saved = orderRepository.save(order);

        recordStatusHistory(orgId, saved.getId(), previous, OrderStatus.DELIVERED, "Delivery confirmed");
        auditService.record("ORDER_DELIVERED", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", OrderStatus.DELIVERED.name()));
        outboxService.publish(orgId, "ORDER", saved.getId(), "OrderDelivered", "fulfillment.order_delivered",
                Map.of("orderId", saved.getId(), "orderNumber", saved.getOrderNumber()));
        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    /**
     * Cancels an unshipped order and automatically releases any active stock reservations.
     */
    @Transactional
    public OrderResponse cancelOrder(Long orgId, Long orderId, String reason) {
        Order order = requireOrderWithItems(orgId, orderId);
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.CANCELLED);

        if (previous == OrderStatus.CONFIRMED || previous == OrderStatus.PROCESSING) {
            inventoryService.releaseReservationsForOrder(
                    orgId, order.getId(), ReservationStatus.RELEASED, "Order cancelled: " + reason);
        }

        Order saved = orderRepository.save(order);
        recordStatusHistory(orgId, saved.getId(), previous, OrderStatus.CANCELLED, reason);
        auditService.record("ORDER_CANCELLED", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", OrderStatus.CANCELLED.name(), "reason", reason));
        outboxService.publish(orgId, "ORDER", saved.getId(), "OrderCancelled", "order.cancelled",
                Map.of("orderId", saved.getId(), "reason", reason));

        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    @Transactional
    public OrderResponse markReturned(Long orgId, Long orderId, String reason) {
        Order order = requireOrderWithItems(orgId, orderId);
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.RETURNED);
        Order saved = orderRepository.save(order);

        recordStatusHistory(orgId, saved.getId(), previous, OrderStatus.RETURNED, reason);
        auditService.record("ORDER_RETURNED", "ORDER", saved.getId(),
                Map.of("status", previous.name()), Map.of("status", OrderStatus.RETURNED.name(), "reason", reason));
        return OrderResponse.from(saved, loadCustomerName(orgId, saved.getCustomerId()), true);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orgId, Long orderId) {
        Order order = requireOrderWithItems(orgId, orderId);
        return OrderResponse.from(order, loadCustomerName(orgId, order.getCustomerId()), true);
    }

    @Transactional(readOnly = true)
    public List<OrderStatusHistoryResponse> getOrderTimeline(Long orgId, Long orderId) {
        requireOrderWithItems(orgId, orderId);
        return historyRepository
                .findByOrganizationIdAndOrderIdOrderByCreatedAtAscIdAsc(orgId, orderId)
                .stream()
                .map(OrderStatusHistoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> searchOrders(
            Long orgId, OrderStatus status, Long customerId, String search, Pageable pageable) {
        String normalizedSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<Order> page = orderRepository.searchOrders(orgId, status, customerId, normalizedSearch, pageable);

        Set<Long> customerIds = page.getContent().stream().map(Order::getCustomerId).collect(Collectors.toSet());
        Map<Long, String> customerNames = customerIds.isEmpty()
                ? Map.of()
                : customerRepository.findByOrganizationIdAndIdIn(orgId, customerIds).stream()
                        .collect(Collectors.toMap(Customer::getId, Customer::getFullName));

        return PageResponse.from(page.map(o -> OrderResponse.from(
                o, customerNames.getOrDefault(o.getCustomerId(), "Customer #" + o.getCustomerId()), false)));
    }

    private OrderItem buildOrderItem(Long orgId, Order order, OrderItemInput input) {
        Product product = productRepository.findByIdAndOrganizationId(input.productId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", input.productId()));
        if (!product.isActive()) {
            throw new BusinessException("Product is inactive: " + product.getSku());
        }
        Warehouse warehouse = warehouseRepository.findByIdAndOrganizationId(input.warehouseId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", input.warehouseId()));
        if (!warehouse.isActive()) {
            throw new BusinessException("Warehouse is inactive: " + warehouse.getCode());
        }

        BigDecimal discount = input.discountAmount() != null ? input.discountAmount() : BigDecimal.ZERO;
        return new OrderItem(
                orgId,
                order,
                product.getId(),
                input.warehouseId(),
                product.getSku(),
                product.getName(),
                input.quantity(),
                product.getSellingPrice(),
                discount,
                product.getTaxRate()
        );
    }

    private Order requireOrderWithItems(Long orgId, Long orderId) {
        return orderRepository.findWithItemsByIdAndOrganizationId(orderId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
    }

    private void recordStatusHistory(Long orgId, Long orderId, OrderStatus from, OrderStatus to, String reason) {
        historyRepository.save(new OrderStatusHistory(
                orgId, orderId, from, to, reason, TenantContext.getUserId()));
    }

    private String loadCustomerName(Long orgId, Long customerId) {
        return customerRepository.findByIdAndOrganizationId(customerId, orgId)
                .map(Customer::getFullName)
                .orElse("Customer #" + customerId);
    }
}
