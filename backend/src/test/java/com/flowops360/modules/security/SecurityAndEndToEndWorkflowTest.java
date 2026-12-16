package com.flowops360.modules.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.identity.api.AuthController.LoginRequest;
import com.flowops360.modules.identity.api.AuthController.RegisterOrganizationRequest;
import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.LoginAttemptRepository;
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
import com.flowops360.modules.order.application.dto.OrderDtos.ReturnOrderRequest;
import com.flowops360.modules.payment.application.dto.PaymentDtos.InitiatePaymentRequest;
import com.flowops360.modules.payment.application.dto.RefundDtos.CreateRefundRequest;
import com.flowops360.modules.payment.infrastructure.gateway.SandboxPaymentGatewayAdapter;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SwitchPlanRequest;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.infrastructure.observability.FlowOpsMetrics;
import com.flowops360.shared.infrastructure.outbox.OutboxEventRepository;
import com.flowops360.shared.infrastructure.web.RateLimitFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndEndToEndWorkflowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private LoginAttemptRepository loginAttemptRepository;
    @Autowired private JwtService jwtService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private SandboxPaymentGatewayAdapter sandboxGateway;

    private static final List<String> ALL_WORKFLOW_PERMS = List.of(
            "CUSTOMER:READ", "CUSTOMER:CREATE", "PRODUCT:READ",
            "WAREHOUSE:READ", "INVENTORY:READ",
            "ORDER:CREATE", "ORDER:READ", "ORDER:CONFIRM", "ORDER:CANCEL",
            "SHIPMENT:CREATE", "SHIPMENT:UPDATE", "RETURN:APPROVE",
            "PAYMENT:INITIATE", "PAYMENT:READ", "REFUND:PROCESS", "INVOICE:READ",
            "RECONCILIATION:IMPORT", "RECONCILIATION:READ",
            "ANALYTICS:READ", "SUBSCRIPTION:READ", "SUBSCRIPTION:MANAGE",
            "PRODUCT:WRITE", "WAREHOUSE:WRITE", "INVENTORY:ADJUST", "USER:MANAGE", "AUDIT_LOG:READ"
    );

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void bruteForceLoginAttemptsLockAccountAndRecordAudit() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String email = "lock+" + s + "@acme.test";

        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "LOCK-" + s, "Lockout Org " + s, email, "Str0ng!Pass123", "Lock Owner"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();

        assertThat(objectMapper.readTree(reg.getResponse().getContentAsString())
                .path("data").path("accessToken").asText()).isNotBlank();

        // 5 consecutive failed attempts lock the account
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new LoginRequest(email, "WrongPass!" + i))))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt even with valid password must return 423 Locked
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "Str0ng!Pass123"))))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_LOCKED"));

        long recentFailures = loginAttemptRepository.countByEmailAndSuccessFalseAndAttemptedAtAfter(
                email.toLowerCase(), Instant.now().minus(5, ChronoUnit.MINUTES));
        assertThat(recentFailures).isGreaterThanOrEqualTo(5);

        // Unlock cleanly via DB for hygiene
        User u = userRepository.findByEmail(email.toLowerCase()).orElseThrow();
        assertThat(u.isAccountLocked(Instant.now())).isTrue();
        u.recordSuccessfulLogin();
        userRepository.save(u);
    }

    @Test
    @SuppressWarnings("unchecked")
    void rateLimitFilterEnforces429WithRetryAfterHeader() throws Exception {
        ObjectProvider<StringRedisTemplate> emptyRedis = mock(ObjectProvider.class);
        FlowOpsMetrics metrics = new FlowOpsMetrics(new SimpleMeterRegistry(), mock(OutboxEventRepository.class));
        RateLimitFilter filter = new RateLimitFilter(emptyRedis, objectMapper, metrics, true, 10, 2);

        FilterChain passChain = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("198.51.100.42");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, passChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr("198.51.100.42");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, passChain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blockedRes.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void completeWorkflowsAtoEAndCrossTenantIsolation() throws Exception {
        String s1 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String s2 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        // Register Org A & Org B (Workflow E onboarding + trial)
        MvcResult orgARes = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "ENT-A-" + s1, "Enterprise Alpha " + s1, "alice+" + s1 + "@alpha.test", "Alpha!Pass123", "Alice Ops"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orgAData = objectMapper.readTree(orgARes.getResponse().getContentAsString()).path("data");
        long orgAId = orgAData.path("organizationId").asLong();
        long userAId = orgAData.path("userId").asLong();
        String tokenA = jwtService.generateAccessToken(
                userAId, orgAId, "alice+" + s1 + "@alpha.test", List.of("ORG_ADMIN"), ALL_WORKFLOW_PERMS);

        MvcResult orgBRes = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "ENT-B-" + s2, "Competitor Beta " + s2, "bob+" + s2 + "@beta.test", "Beta!Pass123", "Bob Rival"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orgBData = objectMapper.readTree(orgBRes.getResponse().getContentAsString()).path("data");
        long orgBId = orgBData.path("organizationId").asLong();
        long userBId = orgBData.path("userId").asLong();
        String tokenB = jwtService.generateAccessToken(
                userBId, orgBId, "bob+" + s2 + "@beta.test", List.of("ORG_ADMIN"), ALL_WORKFLOW_PERMS);

        // Workflow E continued: upgrade Org A subscription to ENTERPRISE so BI/AI unlocked
        mockMvc.perform(post("/api/v1/subscriptions/switch")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwitchPlanRequest("ENTERPRISE", "MONTHLY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.code").value("ENTERPRISE"));

        // Seed Tenant A customer, product, warehouse, stock (30 units)
        TenantContext.setContext(orgAId, userAId, false);
        Customer custA = customerRepository.save(
                new Customer(orgAId, "CUST-" + s1, "Global Buyer Co", "buyer+" + s1 + "@global.test"));
        Product prodA = productRepository.save(new Product(
                orgAId, "SKU-E2E-" + s1, "Edge Compute Node",
                new BigDecimal("120.00"), new BigDecimal("250.00"), new BigDecimal("0.10"), 5));
        var whA = warehouseService.create(orgAId, new CreateWarehouseRequest("WH-" + s1, "East Hub", null, 1));
        inventoryService.receiveInboundStock(orgAId,
                new InboundStockRequest(whA.id(), prodA.getId(), 30, null, "Initial E2E stock"));
        TenantContext.clear();

        // ---------------- WORKFLOW A: Order -> Confirm/Reserve -> Pay -> Invoice PDF -> Fulfill -> Deliver ----------------
        CreateOrderRequest orderReq = new CreateOrderRequest(
                custA.getId(), "USD", BigDecimal.ZERO, null, "Workflow A E2E",
                List.of(new OrderItemInput(prodA.getId(), whA.id(), 4, BigDecimal.ZERO))
        );
        MvcResult createOrdA = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-ord-a-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderReq)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode ordAJson = objectMapper.readTree(createOrdA.getResponse().getContentAsString()).path("data");
        long orderAId = ordAJson.path("id").asLong();
        String orderANumber = ordAJson.path("orderNumber").asText();
        long itemAId = ordAJson.path("items").get(0).path("id").asLong();

        // Confirm reserves 4 units
        mockMvc.perform(post("/api/v1/orders/" + orderAId + "/confirm")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        // Pay order (immediate sandbox success -> auto invoice & PROCESSING state)
        MvcResult payARes = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-pay-a-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(orderAId, "CARD", "tok_visa_sandbox_4242", "SANDBOX"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andReturn();
        JsonNode payAJson = objectMapper.readTree(payARes.getResponse().getContentAsString()).path("data");
        long paymentAId = payAJson.path("id").asLong();
        String gatewayTxnA = payAJson.path("gatewayTxnId").asText();
        BigDecimal capturedA = payAJson.path("capturedAmount").decimalValue();

        // Verify Invoice PDF downloads cleanly and Tenant B cannot read Tenant A invoice
        MvcResult invList = mockMvc.perform(get("/api/v1/invoices?search=" + orderAId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].orderId").value(orderAId))
                .andReturn();
        long invoiceId = objectMapper.readTree(invList.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();

        byte[] pdf = mockMvc.perform(get("/api/v1/invoices/" + invoiceId + "/pdf")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        // Cross-tenant IDOR verification (Org B blocked from Org A order, payment, invoice)
        mockMvc.perform(get("/api/v1/orders/" + orderAId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/payments/" + paymentAId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/invoices/" + invoiceId + "/pdf").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Fulfill & deliver Order A
        mockMvc.perform(post("/api/v1/orders/" + orderAId + "/fulfill")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FulfillOrderRequest(
                                List.of(new FulfillmentLineRequest(itemAId, 4)), "Full shipment"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));

        mockMvc.perform(post("/api/v1/orders/" + orderAId + "/deliver")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        // ---------------- WORKFLOW D: Return -> Partial Refund ----------------
        mockMvc.perform(post("/api/v1/orders/" + orderAId + "/return")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReturnOrderRequest("Defective batch"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"));

        mockMvc.perform(post("/api/v1/refunds")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-ref-a-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateRefundRequest(paymentAId, null, new BigDecimal("50.00"), "Partial defect", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // ---------------- WORKFLOW B: Confirm/Reserve -> Cancel -> Stock Release ----------------
        MvcResult createOrdB = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-ord-b-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOrderRequest(
                                custA.getId(), "USD", BigDecimal.ZERO, null, "Workflow B cancel",
                                List.of(new OrderItemInput(prodA.getId(), whA.id(), 3, BigDecimal.ZERO))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orderBId = objectMapper.readTree(createOrdB.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/orders/" + orderBId + "/confirm").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/orders/" + orderBId + "/cancel")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelOrderRequest("Customer cancelled"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // ---------------- WORKFLOW C: Webhook HMAC Verification + Duplicate Protection + Reconciliation ----------------
        MvcResult createOrdC = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-ord-c-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOrderRequest(
                                custA.getId(), "USD", BigDecimal.ZERO, null, "Workflow C webhook",
                                List.of(new OrderItemInput(prodA.getId(), whA.id(), 1, BigDecimal.ZERO))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orderCId = objectMapper.readTree(createOrdC.getResponse().getContentAsString()).path("data").path("id").asLong();
        mockMvc.perform(post("/api/v1/orders/" + orderCId + "/confirm").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        MvcResult payCRes = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "e2e-pay-c-" + s1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(orderCId, "BANK_ACH", "tok_async_ach_" + s1, "SANDBOX"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andReturn();
        String asyncTxnId = objectMapper.readTree(payCRes.getResponse().getContentAsString())
                .path("data").path("gatewayTxnId").asText();

        String badEvtId = "evt_bad_" + s1;
        String invalidPayload = """
                {"eventId":"%s","eventType":"PAYMENT_SUCCEEDED","gatewayTxnId":"%s"}
                """.formatted(badEvtId, asyncTxnId).trim();
        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", "sha256=bad000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isUnauthorized());

        String validEvtId = "evt_ok_" + s1;
        String validPayload = """
                {"eventId":"%s","eventType":"PAYMENT_SUCCEEDED","gatewayTxnId":"%s"}
                """.formatted(validEvtId, asyncTxnId).trim();
        String validSig = "sha256=" + sandboxGateway.computeHmacSha256(validPayload);

        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(false));

        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(true));

        // CSV Reconciliation against Payment A gatewayTxnId
        String csv = String.join("\n",
                "external_txn_id,order_ref,amount,currency,txn_date",
                gatewayTxnA + "," + orderANumber + "," + capturedA + ",USD," + LocalDate.now()
        );
        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "statement.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/reconciliation/import")
                        .file(csvFile)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.matchedCount").value(1));

        // Workflow E BI Dashboard query verifies cached SQL pushdown output
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOrders").value(3))
                .andExpect(jsonPath("$.data.totalRefunded").value(50.0));
    }

    @Test
    void erpCatalogBulkImportPriceHistoryProcurementUsersAndAuditTrail() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "ERP-" + s, "ERP Corp " + s, "erp+" + s + "@corp.test", "Erp!Pass123", "ERP Admin"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode regData = objectMapper.readTree(reg.getResponse().getContentAsString()).path("data");
        long orgId = regData.path("organizationId").asLong();
        long userId = regData.path("userId").asLong();
        String token = jwtService.generateAccessToken(
                userId, orgId, "erp+" + s + "@corp.test", List.of("ORGANIZATION_ADMIN"), ALL_WORKFLOW_PERMS);

        var wh = warehouseService.create(orgId, new CreateWarehouseRequest("ERP-WH-" + s, "Main Depot", null, 1));

        // 1. Create product, update price, verify price history (2 entries), bulk import (1 new, 1 dup), archive
        MvcResult pRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"ERP-SKU-%s","name":"Fiber Switch","costPrice":100.00,"sellingPrice":220.00,"taxRate":0.10,"reorderLevel":5,"imageUrl":"https://example.com/switch.png"}
                                """.formatted(s)))
                .andExpect(status().isCreated())
                .andReturn();
        long prodId = objectMapper.readTree(pRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/products/" + prodId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Fiber Switch Pro","costPrice":110.00,"sellingPrice":245.00,"taxRate":0.10,"reorderLevel":5,"active":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Fiber Switch Pro"));

        mockMvc.perform(get("/api/v1/products/" + prodId + "/price-history")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(post("/api/v1/products/bulk-import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[
                                  {"sku":"ERP-SKU-%s","name":"Dup Switch","costPrice":100,"sellingPrice":200},
                                  {"sku":"ERP-BULK-%s","name":"Optical Transceiver","costPrice":15,"sellingPrice":45}
                                ]}
                                """.formatted(s, s)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(1))
                .andExpect(jsonPath("$.data.skippedCount").value(1));

        // 2. Supplier -> Purchase Order -> Receive directly adds stock to warehouse
        MvcResult supRes = mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"SUP-%s","name":"Optical Vendors Ltd","contactName":"Rajesh","email":"vendor+%s@opt.test","leadTimeDays":5}
                                """.formatted(s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        long supId = objectMapper.readTree(supRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult poRes = mockMvc.perform(post("/api/v1/procurement/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplierId":%d,"warehouseId":%d,"productId":%d,"quantity":25,"unitCost":95.00,"notes":"Initial PO"}
                                """.formatted(supId, wh.id(), prodId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ORDERED"))
                .andReturn();
        long poId = objectMapper.readTree(poRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/procurement/orders/" + poId + "/receive")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));

        mockMvc.perform(get("/api/v1/products/" + prodId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(25));

        // 3. User Management + Audit Log verification
        MvcResult uRes = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"sales+%s@corp.test","fullName":"Sales Lead","password":"Sales!Pass123","roleName":"SALES_MANAGER"}
                                """.formatted(s)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.roles[0]").value("SALES_MANAGER"))
                .andReturn();
        long teamUserId = objectMapper.readTree(uRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        String teamToken = jwtService.generateAccessToken(
                teamUserId, orgId, "sales+" + s + "@corp.test", List.of("SALES_MANAGER"), List.of("ORDER:READ"));
        mockMvc.perform(get("/api/v1/orders").header("Authorization", "Bearer " + teamToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/users/" + teamUserId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\",\"unlockAccount\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        // Disabled user's previously issued JWT is immediately rejected with 401
        mockMvc.perform(get("/api/v1/orders").header("Authorization", "Bearer " + teamToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/audit-logs?entityType=PURCHASE_ORDER")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // Deactivate product safely
        mockMvc.perform(delete("/api/v1/products/" + prodId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
    }
}
