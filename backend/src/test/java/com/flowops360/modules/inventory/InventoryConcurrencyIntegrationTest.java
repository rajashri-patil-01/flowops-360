package com.flowops360.modules.inventory;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.WarehouseService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InventoryResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockTransferRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.InsufficientStockException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class InventoryConcurrencyIntegrationTest {

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private OrderService orderService;

    @AfterEach
    void cleanupContext() {
        TenantContext.clear();
    }

    @Test
    void concurrentOrderConfirmationsNeverOversellInventory() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Organization org = organizationRepository.save(
                new Organization("CONC-" + suffix, "Concurrency Corp", "conc+" + suffix + "@test.io", "USD"));
        Long orgId = org.getId();

        TenantContext.setContext(orgId, null, false);
        Customer customer = customerRepository.save(
                new Customer(orgId, "CUST-" + suffix, "Concurrent Buyer", "buyer+" + suffix + "@test.io"));
        Product product = productRepository.save(
                new Product(orgId, "SKU-CONC-" + suffix, "High-Demand Server",
                        new BigDecimal("500.00"), new BigDecimal("900.00"), new BigDecimal("0.10"), 2));
        var wh = warehouseService.create(orgId, new CreateWarehouseRequest("WH-" + suffix, "Primary Hub", null, 1));
        inventoryService.receiveInboundStock(orgId,
                new InboundStockRequest(wh.id(), product.getId(), 5, null, "Initial stock"));

        // Create 8 separate DRAFT orders each requesting 2 units (total demand = 16 vs supply = 5).
        List<Long> orderIds = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            OrderResponse created = orderService.createOrder(orgId, "idem-" + suffix + "-" + i,
                    new CreateOrderRequest(customer.getId(), "USD", BigDecimal.ZERO, null, null,
                            List.of(new OrderItemInput(product.getId(), wh.id(), 2, BigDecimal.ZERO))));
            orderIds.add(created.id());
        }
        TenantContext.clear();

        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch ready = new CountDownLatch(8);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger insufficientCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (Long orderId : orderIds) {
            futures.add(pool.submit(() -> {
                TenantContext.setContext(orgId, null, false);
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    orderService.confirmOrder(orgId, orderId);
                    succeeded.incrementAndGet();
                } catch (InsufficientStockException ex) {
                    insufficientCount.incrementAndGet();
                } finally {
                    TenantContext.clear();
                }
                return null;
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // Only 2 orders of 2 units (= 4 reserved) can succeed out of 5 available units; 6 must fail.
        assertThat(succeeded.get()).isEqualTo(2);
        assertThat(insufficientCount.get()).isEqualTo(6);

        InventoryResponse finalStock = inventoryService.getStockDetails(orgId, wh.id(), product.getId());
        assertThat(finalStock.totalStock()).isEqualTo(5);
        assertThat(finalStock.reservedStock()).isEqualTo(4);
        assertThat(finalStock.availableStock()).isEqualTo(1);
    }

    @Test
    void bidirectionalConcurrentTransfersExecuteWithoutDeadlock() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Organization org = organizationRepository.save(
                new Organization("XFER-" + suffix, "Transfer Corp", "xfer+" + suffix + "@test.io", "USD"));
        Long orgId = org.getId();

        TenantContext.setContext(orgId, null, false);
        Product product = productRepository.save(
                new Product(orgId, "SKU-XFER-" + suffix, "Switch",
                        new BigDecimal("100.00"), new BigDecimal("200.00"), BigDecimal.ZERO, 2));
        var wh1 = warehouseService.create(orgId, new CreateWarehouseRequest("W1-" + suffix, "East", null, 1));
        var wh2 = warehouseService.create(orgId, new CreateWarehouseRequest("W2-" + suffix, "West", null, 2));
        inventoryService.receiveInboundStock(orgId, new InboundStockRequest(wh1.id(), product.getId(), 50, null, "Init"));
        inventoryService.receiveInboundStock(orgId, new InboundStockRequest(wh2.id(), product.getId(), 50, null, "Init"));
        TenantContext.clear();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            final boolean forward = (i % 2 == 0);
            futures.add(pool.submit(() -> {
                TenantContext.setContext(orgId, null, false);
                start.await(5, TimeUnit.SECONDS);
                try {
                    inventoryService.transferStock(orgId, new StockTransferRequest(
                            forward ? wh1.id() : wh2.id(),
                            forward ? wh2.id() : wh1.id(),
                            product.getId(),
                            5,
                            "Bidirectional test"
                    ));
                } finally {
                    TenantContext.clear();
                }
                return null;
            }));
        }

        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        pool.shutdown();

        InventoryResponse s1 = inventoryService.getStockDetails(orgId, wh1.id(), product.getId());
        InventoryResponse s2 = inventoryService.getStockDetails(orgId, wh2.id(), product.getId());
        assertThat(s1.totalStock() + s2.totalStock()).isEqualTo(100);
        assertThat(s1.totalStock()).isEqualTo(50);
        assertThat(s2.totalStock()).isEqualTo(50);
    }
}
