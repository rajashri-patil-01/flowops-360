package com.flowops360.modules.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.identity.api.AuthController.RegisterOrganizationRequest;
import com.flowops360.modules.identity.security.JwtService;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.WarehouseService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.payment.application.PaymentService;
import com.flowops360.modules.payment.application.dto.PaymentDtos.InitiatePaymentRequest;
import com.flowops360.modules.tenant.application.SubscriptionExpiryScheduler;
import com.flowops360.modules.tenant.application.dto.SaaSDtos.SwitchPlanRequest;
import com.flowops360.modules.tenant.domain.SubscriptionStatus;
import com.flowops360.modules.tenant.domain.TenantSubscription;
import com.flowops360.modules.tenant.infrastructure.TenantSubscriptionRepository;
import com.flowops360.shared.application.TenantContext;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SaaSAndAiPlatformIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private OrderService orderService;
    @Autowired private PaymentService paymentService;
    @Autowired private TenantSubscriptionRepository subscriptionRepository;
    @Autowired private SubscriptionExpiryScheduler expiryScheduler;

    private HttpServer mockPythonServer;

    @AfterEach
    void cleanup() {
        TenantContext.clear();
        if (mockPythonServer != null) {
            mockPythonServer.stop(0);
            mockPythonServer = null;
        }
    }

    @Test
    void saasOnboardingFeatureGatingUsageLimitsBillingExpirationBiReportsAndAiFallback() throws Exception {
        String s1 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String s2 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        // 1. Register Organization A (starts 14-day TRIAL) and Organization B
        MvcResult regA = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "SAAS-A-" + s1, "SaaS Alpha " + s1, "alpha+" + s1 + "@saas.io", "Pass1234!", "Alpha Admin"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode authA = objectMapper.readTree(regA.getResponse().getContentAsString()).path("data");
        String tokenA = authA.path("accessToken").asText();
        long orgAId = authA.path("organizationId").asLong();
        long userAId = authA.path("userId").asLong();

        MvcResult regB = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "SAAS-B-" + s2, "SaaS Beta " + s2, "beta+" + s2 + "@saas.io", "Pass1234!", "Beta Admin"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode authB = objectMapper.readTree(regB.getResponse().getContentAsString()).path("data");
        String tokenB = authB.path("accessToken").asText();

        // Verify TRIAL provisioned cleanly & plans list works
        mockMvc.perform(get("/api/v1/subscriptions/current")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TRIALING"))
                .andExpect(jsonPath("$.data.plan.code").value("TRIAL"))
                .andExpect(jsonPath("$.data.effective").value(true));

        // 2. Downgrade Org A to STARTER -> maxWarehouses=2, no BI_ANALYTICS/ANALYTICS_AI/REPORT_EXPORT
        mockMvc.perform(post("/api/v1/subscriptions/switch")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwitchPlanRequest("STARTER", "MONTHLY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.plan.code").value("STARTER"));

        // Feature gating on STARTER blocks BI dashboard, AI forecast, and report export
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports/export")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("reportType", "SALES")
                        .param("format", "CSV"))
                .andExpect(status().isForbidden());

        // Warehouse quota on STARTER allows 2 warehouses and rejects 3rd (403 SUBSCRIPTION_LIMIT_EXCEEDED)
        mockMvc.perform(post("/api/v1/warehouses")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWarehouseRequest("WH1-" + s1, "Hub 1", null, 1))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/warehouses")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWarehouseRequest("WH2-" + s1, "Hub 2", null, 2))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/warehouses")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWarehouseRequest("WH3-" + s1, "Hub 3", null, 3))))
                .andExpect(status().isForbidden());

        // 3. Upgrade Org A to ENTERPRISE -> records sandbox billing invoice & unlocks BI + AI + Reports
        mockMvc.perform(post("/api/v1/subscriptions/switch")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwitchPlanRequest("ENTERPRISE", "ANNUAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.code").value("ENTERPRISE"));

        mockMvc.perform(get("/api/v1/billing/history")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].status").value("PAID"));

        // Seed order + payment in Org A for BI & Reports & AI
        TenantContext.setContext(orgAId, userAId, false);
        Customer custA = customerRepository.save(new Customer(orgAId, "C-" + s1, "Buyer A", "ba+" + s1 + "@saas.io"));
        Product prodA = productRepository.save(new Product(
                orgAId, "AI-SKU-" + s1, "Smart Gateway", new BigDecimal("50.00"), new BigDecimal("120.00"),
                new BigDecimal("0.10"), 5));
        var whPage = warehouseService.search(orgAId, true, null, org.springframework.data.domain.PageRequest.of(0, 5));
        long wh1Id = whPage.items().get(0).id();
        inventoryService.receiveInboundStock(orgAId, new InboundStockRequest(wh1Id, prodA.getId(), 20, null, "Seed"));
        OrderResponse ord = orderService.createOrder(orgAId, "bi-ord-" + s1, new CreateOrderRequest(
                custA.getId(), "USD", BigDecimal.ZERO, null, "BI order",
                List.of(new OrderItemInput(prodA.getId(), wh1Id, 3, BigDecimal.ZERO))));
        orderService.confirmOrder(orgAId, ord.id());
        paymentService.initiatePayment(orgAId, "bi-pay-" + s1,
                new InitiatePaymentRequest(ord.id(), "CARD", "tok_visa_bi_1234", "SANDBOX"));
        TenantContext.clear();

        // 4. Verify BI dashboard & Strict Tenant Isolation (Org A sees $396 revenue, Org B sees $0)
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRevenue").value(396.00))
                .andExpect(jsonPath("$.data.totalOrders").value(1))
                .andExpect(jsonPath("$.data.topSellingProducts[0].sku").value("AI-SKU-" + s1));

        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRevenue").value(0.00))
                .andExpect(jsonPath("$.data.totalOrders").value(0));

        // 5. Verify Authorized CSV & PDF Report Exports + Unauthorized user rejection
        MvcResult csvRes = mockMvc.perform(get("/api/v1/reports/export")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("reportType", "SALES")
                        .param("format", "CSV"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(csvRes.getResponse().getContentAsString()).contains(ord.orderNumber());

        MvcResult pdfRes = mockMvc.perform(get("/api/v1/reports/export")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("reportType", "WAREHOUSE")
                        .param("format", "PDF"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        assertThat(new String(pdfRes.getResponse().getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII))
                .isEqualTo("%PDF-");

        String viewerNoExportToken = jwtService.generateAccessToken(
                userAId, orgAId, "viewer@saas.io", List.of("WAREHOUSE_STAFF"), List.of("ANALYTICS:READ"));
        mockMvc.perform(get("/api/v1/reports/export")
                        .header("Authorization", "Bearer " + viewerNoExportToken)
                        .param("reportType", "SALES")
                        .param("format", "CSV"))
                .andExpect(status().isForbidden());

        // 6. Python Service Offline Graceful Handling -> records FAILED analytics job without crashing
        mockMvc.perform(post("/api/v1/forecasts/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + prodA.getId() + ",\"horizonDays\":14,\"frequency\":\"WEEKLY\"}"))
                .andExpect(status().isInternalServerError());

        mockMvc.perform(get("/api/v1/analytics/jobs")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("FAILED"));

        // 7. Start live stub HTTP server for Python FastAPI endpoint on port 19999 & verify X-Analytics-Service-Key + persistence + isolation
        startMockPythonServer();
        mockMvc.perform(post("/api/v1/forecasts/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + prodA.getId() + ",\"horizonDays\":14,\"frequency\":\"WEEKLY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.modelName").value("RIDGE_SEASONAL_AUTOREGRESSIVE"))
                .andExpect(jsonPath("$.data.predictions.length()").value(1));

        mockMvc.perform(post("/api/v1/recommendations/generate")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        MvcResult anomRes = mockMvc.perform(post("/api/v1/anomalies/scan")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].anomalyType").value("UNUSUAL_AMOUNT"))
                .andReturn();
        long anomId = objectMapper.readTree(anomRes.getResponse().getContentAsString())
                .path("data").get(0).path("id").asLong();

        // Org B cannot review Org A's anomaly
        mockMvc.perform(patch("/api/v1/anomalies/" + anomId + "/review")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED_ISSUE\",\"notes\":\"Cross-tenant attempt\"}"))
                .andExpect(status().isNotFound());

        // 8. Platform Super-Admin Authorization
        mockMvc.perform(get("/api/v1/organizations/platform")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        String superToken = jwtService.generateAccessToken(
                userAId, null, "super@flowops360.io", List.of("SUPER_ADMIN"), List.of("ORG:MANAGE_ALL"));
        mockMvc.perform(get("/api/v1/organizations/platform")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // 9. Subscription Expiration Enforcement (402 Payment Required)
        TenantSubscription subA = subscriptionRepository.findTopByOrganizationIdOrderByCreatedAtDescIdDesc(orgAId).orElseThrow();
        TenantSubscription expiredSub = new TenantSubscription(
                orgAId, subA.getPlanId(), SubscriptionStatus.ACTIVE, "MONTHLY",
                null, Instant.now().minus(35, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS), "Expired");
        subscriptionRepository.save(expiredSub);
        expiryScheduler.expireElapsedSubscriptions();

        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isPaymentRequired());
    }

    private void startMockPythonServer() throws Exception {
        mockPythonServer = HttpServer.create(new InetSocketAddress(19999), 0);
        mockPythonServer.createContext("/internal/v1/forecasts/demand", ex -> {
            assertThat(ex.getRequestHeaders().getFirst("X-Analytics-Service-Key")).isEqualTo("test-analytics-key");
            String body = """
                    {"organization_id":1,"product_id":1,"sku":"AI-SKU","frequency":"WEEKLY","horizon_days":14,
                     "evaluation":{"model_name":"RIDGE_SEASONAL_AUTOREGRESSIVE","model_version":"v1.0-sklearn-ridge",
                       "sufficient_data":true,"train_observations":28,"test_observations":7,
                       "baseline_name":"ROLLING_7D_MOVING_AVG","baseline_mae":2.5,"selected_mae":1.8,
                       "wape":0.15,"confidence_level":"HIGH","notes":"Verified"},"predictions":[
                       {"period_start":"2026-12-16","period_end":"2026-12-22","predicted_quantity":21.50,"lower_bound":17.00,"upper_bound":26.00}
                     ]}""";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockPythonServer.createContext("/internal/v1/recommendations/inventory", ex -> {
            String body = """
                    {"organization_id":1,"recommendations":[
                      {"warehouse_id":1,"warehouse_code":"WH1","product_id":1,"sku":"AI-SKU",
                       "recommendation_type":"REORDER_RECOMMENDED","avg_daily_demand":3.200,
                       "estimated_days_to_depletion":5.3,"estimated_depletion_date":"2026-12-21",
                       "suggested_safety_stock":8,"suggested_reorder_point":30,"recommended_reorder_qty":60,
                       "confidence":"MEDIUM","reason":"Stock below reorder point"}
                    ]}""";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockPythonServer.createContext("/internal/v1/anomalies/detect", ex -> {
            String body = """
                    {"organization_id":1,"analyzed_payments":1,"analyzed_reconciliations":0,"anomalies":[
                      {"source_type":"PAYMENT","source_id":1,"anomaly_type":"UNUSUAL_AMOUNT",
                       "severity":"HIGH","score":0.910,"reason":"Test Z-score outlier signal"}
                    ]}""";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockPythonServer.start();
    }
}
