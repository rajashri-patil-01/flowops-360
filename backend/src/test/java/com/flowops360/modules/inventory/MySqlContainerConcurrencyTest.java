package com.flowops360.modules.inventory;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.WarehouseService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.InsufficientStockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class MySqlContainerConcurrencyTest {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("flowops360_tc")
            .withUsername("flowops")
            .withPassword("flowops_tc_pwd");

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("flowops.security.jwt.secret",
                () -> "testcontainers-jwt-signing-secret-at-least-32-bytes-long");
        registry.add("flowops.payment.webhook-secret", () -> "tc-webhook-secret");
        registry.add("spring.autoconfigure.exclude",
                () -> "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration");
    }

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private OrderService orderService;

    @Test
    void mysqlFlywayAndPessimisticLockReservationWorks() {
        String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Organization org = organizationRepository.save(new Organization("TC-" + s, "TC Corp", "tc@test.io", "USD"));
        TenantContext.setContext(org.getId(), 1L, false);
        try {
            Customer c = customerRepository.save(new Customer(org.getId(), "C-" + s, "TC Buyer", "b@tc.io"));
            Product p = productRepository.save(new Product(org.getId(), "SKU-" + s, "Widget",
                    BigDecimal.TEN, BigDecimal.valueOf(25), BigDecimal.ZERO, 2));
            var wh = warehouseService.create(org.getId(), new CreateWarehouseRequest("WH-" + s, "TC WH", null, 1));
            inventoryService.receiveInboundStock(org.getId(), new InboundStockRequest(wh.id(), p.getId(), 3, null, "Init"));

            var ord1 = orderService.createOrder(org.getId(), null, new CreateOrderRequest(
                    c.getId(), "USD", BigDecimal.ZERO, null, null,
                    List.of(new OrderItemInput(p.getId(), wh.id(), 2, BigDecimal.ZERO))));
            var ord2 = orderService.createOrder(org.getId(), null, new CreateOrderRequest(
                    c.getId(), "USD", BigDecimal.ZERO, null, null,
                    List.of(new OrderItemInput(p.getId(), wh.id(), 2, BigDecimal.ZERO))));

            var confirmed = orderService.confirmOrder(org.getId(), ord1.id());
            assertThat(confirmed.status().name()).isEqualTo("CONFIRMED");

            assertThatThrownBy(() -> orderService.confirmOrder(org.getId(), ord2.id()))
                    .isInstanceOf(InsufficientStockException.class);
        } finally {
            TenantContext.clear();
        }
    }
}
