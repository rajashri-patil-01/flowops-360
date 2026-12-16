package com.flowops360.modules.order;

import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.modules.order.infrastructure.OrderStatusHistoryRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.InsufficientStockException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.idempotency.IdempotencyService;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceMockitoTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderStatusHistoryRepository historyRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ProductRepository productRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private InventoryService inventoryService;
    @Mock private IdempotencyService idempotencyService;
    @Mock private AuditService auditService;
    @Mock private OutboxService outboxService;
    @Mock private SubscriptionService subscriptionService;

    private OrderService orderService;

    @BeforeEach
    void setup() {
        orderService = new OrderService(
                orderRepository, historyRepository, customerRepository, productRepository,
                warehouseRepository, inventoryService, idempotencyService, auditService,
                outboxService, subscriptionService, 30);
    }

    @Test
    void confirmOrderPropagatesInsufficientStockWithoutSavingConfirmedOrder() {
        Order order = new Order(1L, 5L, "ORD-TEST1", "USD", null, null);
        OrderItem item = new OrderItem(1L, order, 10L, 20L, "SKU-1", "Item 1", 4,
                BigDecimal.valueOf(50), BigDecimal.ZERO, BigDecimal.ZERO);
        order.addItem(item);

        when(orderRepository.findWithItemsByIdAndOrganizationId(99L, 1L)).thenReturn(Optional.of(order));
        when(inventoryService.reserveStockForOrder(eq(1L), any(), any(), anyInt()))
                .thenThrow(new InsufficientStockException(10L, 20L, 4, 1));

        assertThatThrownBy(() -> orderService.confirmOrder(1L, 99L))
                .isInstanceOf(InsufficientStockException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void rejectsDeliveringDraftOrder() {
        Order order = new Order(1L, 5L, "ORD-TEST2", "USD", null, null);
        when(orderRepository.findWithItemsByIdAndOrganizationId(100L, 1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.markDelivered(1L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Invalid order transition");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DRAFT);
    }
}
