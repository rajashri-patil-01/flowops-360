package com.flowops360.modules.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.identity.security.JwtService;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.WarehouseService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.CancelOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.FulfillOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.FulfillmentLineRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryOrderLifecycleIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;

    private static final List<String> ALL_ORG_PERMS = List.of(
            "WAREHOUSE:WRITE", "WAREHOUSE:READ", "INVENTORY:ADJUST", "INVENTORY:TRANSFER",
            "INVENTORY:READ", "ORDER:CREATE", "ORDER:CONFIRM", "ORDER:MODIFY",
            "ORDER:CANCEL", "ORDER:READ", "SHIPMENT:CREATE", "SHIPMENT:UPDATE", "RETURN:APPROVE"
    );

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void fullOrderLifecyclePartialFulfillmentCancellationAndMultiTenantIsolation() throws Exception {
        String s1 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String s2 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Organization orgA = organizationRepository.save(new Organization("ORGA-" + s1, "Org A", "a+" + s1 + "@test.io", "USD"));
        Organization orgB = organizationRepository.save(new Organization("ORGB-" + s2, "Org B", "b+" + s2 + "@test.io", "USD"));
        User userA = userRepository.save(new User(orgA.getId(), "admin+" + s1 + "@orga.io", "$2a$12$dummyhash", "Admin A"));
        User userB = userRepository.save(new User(orgB.getId(), "admin+" + s2 + "@orgb.io", "$2a$12$dummyhash", "Admin B"));

        TenantContext.setContext(orgA.getId(), userA.getId(), false);
        Customer custA = customerRepository.save(new Customer(orgA.getId(), "CA-" + s1, "Alice Corp", "alice+" + s1 + "@test.io"));
        Product prodA = productRepository.save(new Product(orgA.getId(), "SKU-A-" + s1, "Router",
                new BigDecimal("40.00"), new BigDecimal("100.00"), new BigDecimal("0.10"), 3));
        var whA = warehouseService.create(orgA.getId(), new CreateWarehouseRequest("WHA-" + s1, "Org A Hub", null, 1));
        inventoryService.receiveInboundStock(orgA.getId(), new InboundStockRequest(whA.id(), prodA.getId(), 10, null, "Init"));
        TenantContext.clear();

        String tokenA = jwtService.generateAccessToken(userA.getId(), orgA.getId(), userA.getEmail(),
                List.of("ORGANIZATION_ADMIN"), ALL_ORG_PERMS);
        String tokenB = jwtService.generateAccessToken(userB.getId(), orgB.getId(), userB.getEmail(),
                List.of("ORGANIZATION_ADMIN"), ALL_ORG_PERMS);

        // 1. Idempotent order creation (subtotal = 5 * 100 = 500, tax = 50, total = 550)
        CreateOrderRequest createReq = new CreateOrderRequest(
                custA.getId(), "USD", BigDecimal.ZERO, null, "Urgent order",
                List.of(new OrderItemInput(prodA.getId(), whA.id(), 5, BigDecimal.ZERO)));
        String idemKey = "order-idem-" + s1;

        MvcResult res1 = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(550.00))
                .andReturn();

        Long orderId = objectMapper.readTree(res1.getResponse().getContentAsString()).path("data").path("id").asLong();
        Long orderItemId = objectMapper.readTree(res1.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();

        // Duplicate request with same Idempotency-Key returns same order ID
        MvcResult resDup = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long dupId = objectMapper.readTree(resDup.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertThat(dupId).isEqualTo(orderId);

        // 2. Multi-tenant isolation: Org B cannot view or confirm Org A's order or warehouse
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/inventory/warehouses/" + whA.id() + "/products/" + prodA.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 3. Reject invalid transition DRAFT -> DELIVERED
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));

        // 4. Confirm order -> reserves 5 units (available = 5, reserved = 5)
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/v1/inventory/warehouses/" + whA.id() + "/products/" + prodA.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableStock").value(5))
                .andExpect(jsonPath("$.data.reservedStock").value(5));

        // 5. Move to PROCESSING and record partial shipment (2 of 5 units)
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/process")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"));

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/fulfill")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FulfillOrderRequest(
                                List.of(new FulfillmentLineRequest(orderItemId, 2)), "Batch 1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_SHIPPED"));

        // Remaining 3 units shipped -> SHIPPED
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/fulfill")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FulfillOrderRequest(
                                List.of(new FulfillmentLineRequest(orderItemId, 3)), "Batch 2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));

        // Reject cancellation after SHIPPED
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelOrderRequest("Late cancel"))))
                .andExpect(status().isUnprocessableEntity());

        // Deliver order -> DELIVERED, stock total = 5, reserved = 0, available = 5
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        mockMvc.perform(get("/api/v1/inventory/warehouses/" + whA.id() + "/products/" + prodA.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStock").value(5))
                .andExpect(jsonPath("$.data.reservedStock").value(0))
                .andExpect(jsonPath("$.data.availableStock").value(5));

        // 6. Test cancellation & stock release on a second order
        CreateOrderRequest secondReq = new CreateOrderRequest(
                custA.getId(), "USD", BigDecimal.ZERO, null, "Cancel test",
                List.of(new OrderItemInput(prodA.getId(), whA.id(), 4, BigDecimal.ZERO)));

        MvcResult res2 = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long order2Id = objectMapper.readTree(res2.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/orders/" + order2Id + "/confirm")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/orders/" + order2Id + "/cancel")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelOrderRequest("Customer changed mind"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Available stock restored back to 5
        mockMvc.perform(get("/api/v1/inventory/warehouses/" + whA.id() + "/products/" + prodA.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableStock").value(5))
                .andExpect(jsonPath("$.data.reservedStock").value(0));

        // 7. Verify timeline entries exist
        mockMvc.perform(get("/api/v1/orders/" + orderId + "/timeline")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6));
    }
}
