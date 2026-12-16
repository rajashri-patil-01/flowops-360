package com.flowops360.modules.payment;

import com.fasterxml.jackson.databind.JsonNode;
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
import com.flowops360.modules.invoice.application.InvoiceService;
import com.flowops360.modules.invoice.application.dto.InvoiceDtos.CancelInvoiceRequest;
import com.flowops360.modules.invoice.application.dto.InvoiceDtos.InvoiceResponse;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.CreateOrderRequest;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderItemInput;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.payment.application.dto.PaymentDtos.InitiatePaymentRequest;
import com.flowops360.modules.payment.application.dto.PaymentDtos.RetryPaymentRequest;
import com.flowops360.modules.payment.application.dto.RefundDtos.CreateRefundRequest;
import com.flowops360.modules.payment.infrastructure.PaymentWebhookRepository;
import com.flowops360.modules.payment.infrastructure.gateway.SandboxPaymentGatewayAdapter;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ImportStatementJsonRequest;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ResolveRecordRequest;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.StatementRowInput;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FinancialEngineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private WarehouseService warehouseService;
    @Autowired private InventoryService inventoryService;
    @Autowired private OrderService orderService;
    @Autowired private InvoiceService invoiceService;
    @Autowired private SandboxPaymentGatewayAdapter sandboxGateway;
    @Autowired private PaymentWebhookRepository webhookRepository;

    private static final List<String> FINANCE_PERMS = List.of(
            "ORDER:CREATE", "ORDER:CONFIRM", "ORDER:CANCEL", "ORDER:READ",
            "INVENTORY:READ", "PAYMENT:INITIATE", "PAYMENT:READ",
            "REFUND:PROCESS", "INVOICE:READ",
            "RECONCILIATION:IMPORT", "RECONCILIATION:RESOLVE",
            "EVENT:MONITOR", "AUDIT_LOG:READ"
    );

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    private record TenantFixture(
            Organization orgA, User userA, String tokenA,
            Customer custA, Product prodA, Long whAId,
            Organization orgB, User userB, String tokenB
    ) {
    }

    private TenantFixture bootstrapTwoTenants() {
        String s1 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String s2 = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Organization orgA = organizationRepository.save(
                new Organization("ORGA-" + s1, "Acme Alpha " + s1, "alpha+" + s1 + "@test.io", "USD"));
        Organization orgB = organizationRepository.save(
                new Organization("ORGB-" + s2, "Beta Corp " + s2, "beta+" + s2 + "@test.io", "USD"));
        User userA = userRepository.save(
                new User(orgA.getId(), "fin+" + s1 + "@orga.io", "$2a$12$dummyhash", "Finance A"));
        User userB = userRepository.save(
                new User(orgB.getId(), "fin+" + s2 + "@orgb.io", "$2a$12$dummyhash", "Finance B"));

        TenantContext.setContext(orgA.getId(), userA.getId(), false);
        Customer custA = customerRepository.save(
                new Customer(orgA.getId(), "CA-" + s1, "Acme Buyer", "buyer+" + s1 + "@test.io"));
        Product prodA = productRepository.save(new Product(
                orgA.getId(), "FIN-SKU-" + s1, "Enterprise Switch",
                new BigDecimal("40.00"), new BigDecimal("100.00"), new BigDecimal("0.10"), 2));
        var whA = warehouseService.create(orgA.getId(), new CreateWarehouseRequest("WHA-" + s1, "Hub A", null, 1));
        inventoryService.receiveInboundStock(orgA.getId(),
                new InboundStockRequest(whA.id(), prodA.getId(), 50, null, "Initial Stage 4 seed"));
        TenantContext.clear();

        String tokenA = jwtService.generateAccessToken(
                userA.getId(), orgA.getId(), userA.getEmail(), List.of("FINANCE_MANAGER"), FINANCE_PERMS);
        String tokenB = jwtService.generateAccessToken(
                userB.getId(), orgB.getId(), userB.getEmail(), List.of("FINANCE_MANAGER"), FINANCE_PERMS);

        return new TenantFixture(orgA, userA, tokenA, custA, prodA, whA.id(), orgB, userB, tokenB);
    }

    private OrderResponse createAndConfirmOrder(TenantFixture f, int qty) {
        TenantContext.setContext(f.orgA().getId(), f.userA().getId(), false);
        try {
            String idem = "ord-" + UUID.randomUUID();
            OrderResponse created = orderService.createOrder(
                    f.orgA().getId(),
                    idem,
                    new CreateOrderRequest(
                            f.custA().getId(), "USD", BigDecimal.ZERO, null, "Stage 4 test order",
                            List.of(new OrderItemInput(f.prodA().getId(), f.whAId(), qty, BigDecimal.ZERO))
                    )
            );
            return orderService.confirmOrder(f.orgA().getId(), created.id());
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void successfulPaymentIdempotencyInvoicePdfDuplicatePreventionPartialRefundAndIsolation() throws Exception {
        TenantFixture f = bootstrapTwoTenants();
        OrderResponse order = createAndConfirmOrder(f, 2); // subtotal 200, tax 20, total 220.00

        // 1. Raw card PAN is strictly rejected by Bean Validation (400)
        InitiatePaymentRequest rawPanReq = new InitiatePaymentRequest(
                order.id(), "CARD", "4111111111111111", "SANDBOX");
        mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "pay-pan-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rawPanReq)))
                .andExpect(status().isBadRequest());

        // 2. Successful payment with idempotency key
        String payIdemKey = "pay-ok-" + UUID.randomUUID();
        InitiatePaymentRequest okReq = new InitiatePaymentRequest(
                order.id(), "CARD", "tok_visa_sandbox_4242", "SANDBOX");

        MvcResult payRes = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", payIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(okReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.capturedAmount").value(220.00))
                .andExpect(jsonPath("$.data.paymentTokenMasked").value("tok_****4242"))
                .andReturn();

        JsonNode payNode = objectMapper.readTree(payRes.getResponse().getContentAsString()).path("data");
        long paymentId = payNode.path("id").asLong();
        String gatewayTxnId = payNode.path("gatewayTxnId").asText();

        // 3. Duplicate payment request with identical Idempotency-Key replays original payment
        mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", payIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(okReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(paymentId))
                .andExpect(jsonPath("$.data.gatewayTxnId").value(gatewayTxnId));

        // 4. Same Idempotency-Key with altered payload triggers 409 IDEMPOTENCY_CONFLICT
        InitiatePaymentRequest conflictReq = new InitiatePaymentRequest(
                order.id(), "CARD", "tok_other_token", "SANDBOX");
        mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", payIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(conflictReq)))
                .andExpect(status().isConflict());

        // 5. Order moved to PROCESSING / PAID and Invoice was auto-generated
        mockMvc.perform(get("/api/v1/orders/" + order.id())
                        .header("Authorization", "Bearer " + f.tokenA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"));

        MvcResult invListRes = mockMvc.perform(get("/api/v1/invoices")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .param("search", String.valueOf(order.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].status").value("PAID"))
                .andExpect(jsonPath("$.data.items[0].totalAmount").value(220.00))
                .andReturn();

        long invoiceId = objectMapper.readTree(invListRes.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();
        String invoiceNumber = objectMapper.readTree(invListRes.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("invoiceNumber").asText();

        // 6. Duplicate invoice prevention: re-invoking generateForPaidOrder returns existing invoice without duplicating
        TenantContext.setContext(f.orgA().getId(), f.userA().getId(), false);
        InvoiceResponse dupInvCheck = invoiceService.generateForPaidOrder(f.orgA().getId(), order.id(), paymentId);
        TenantContext.clear();
        assertThat(dupInvCheck.id()).isEqualTo(invoiceId);
        assertThat(dupInvCheck.invoiceNumber()).isEqualTo(invoiceNumber);

        // 7. Download immutable PDF invoice
        MvcResult pdfRes = mockMvc.perform(get("/api/v1/invoices/" + invoiceId + "/pdf")
                        .header("Authorization", "Bearer " + f.tokenA()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        String pdfHeader = new String(pdfRes.getResponse().getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII);
        assertThat(pdfHeader).isEqualTo("%PDF-");

        // 8. Partial refund ($50.00 of $220.00) -> PARTIALLY_REFUNDED + CreditNote generated
        CreateRefundRequest partialRefund = new CreateRefundRequest(
                paymentId, null, new BigDecimal("50.00"), "Damaged unit discount", true);
        mockMvc.perform(post("/api/v1/refunds")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "rf-part-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(partialRefund)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.amount").value(50.00));

        mockMvc.perform(get("/api/v1/payments/" + paymentId)
                        .header("Authorization", "Bearer " + f.tokenA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_REFUNDED"))
                .andExpect(jsonPath("$.data.refundedAmount").value(50.00))
                .andExpect(jsonPath("$.data.remainingRefundableAmount").value(170.00));

        // 9. Refund exceeding remaining captured amount ($180 > $170 remaining) -> 422 BUSINESS_RULE_VIOLATION
        CreateRefundRequest excessiveRefund = new CreateRefundRequest(
                paymentId, null, new BigDecimal("180.00"), "Over-refund attempt", true);
        mockMvc.perform(post("/api/v1/refunds")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "rf-over-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(excessiveRefund)))
                .andExpect(status().isUnprocessableEntity());

        // 10. Multi-tenant isolation: Org B cannot access Org A payment or invoice
        mockMvc.perform(get("/api/v1/payments/" + paymentId)
                        .header("Authorization", "Bearer " + f.tokenB()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + f.tokenB()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/invoices/" + invoiceId + "/pdf")
                        .header("Authorization", "Bearer " + f.tokenB()))
                .andExpect(status().isNotFound());
    }

    @Test
    void failedPaymentRetryAndWebhookSignatureVerificationDuplicateProtection() throws Exception {
        TenantFixture f = bootstrapTwoTenants();

        // Part A: Failed payment followed by successful retry
        OrderResponse order1 = createAndConfirmOrder(f, 1); // total 110.00
        MvcResult failRes = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "pay-fail-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(order1.id(), "CARD", "tok_fail_insufficient", "SANDBOX"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.failureCode").value("CARD_DECLINED"))
                .andReturn();

        long failedPaymentId = objectMapper.readTree(failRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/payments/" + failedPaymentId + "/retry")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RetryPaymentRequest("tok_visa_retry_9911"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.attempts.length()").value(2));

        // Part B: Async payment + invalid webhook signature (401) + valid HMAC webhook + duplicate webhook replay
        OrderResponse order2 = createAndConfirmOrder(f, 1);
        MvcResult asyncRes = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "pay-async-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(order2.id(), "BANK_ACH", "tok_async_ach_88", "SANDBOX"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andReturn();

        JsonNode asyncNode = objectMapper.readTree(asyncRes.getResponse().getContentAsString()).path("data");
        long asyncPaymentId = asyncNode.path("id").asLong();
        String asyncTxnId = asyncNode.path("gatewayTxnId").asText();

        String evtId = "evt_" + UUID.randomUUID().toString().substring(0, 10);
        String webhookPayload = """
                {"eventId":"%s","eventType":"PAYMENT_SUCCEEDED","gatewayTxnId":"%s"}
                """.formatted(evtId, asyncTxnId).trim();

        // Invalid signature rejected with 401 and logged
        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", "sha256=deadbeef0000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isUnauthorized());

        assertThat(webhookRepository.findByProviderAndExternalEventId("SANDBOX", evtId))
                .isPresent()
                .get()
                .satisfies(w -> {
                    assertThat(w.isSignatureValid()).isFalse();
                    assertThat(w.getStatus()).isEqualTo("INVALID_SIGNATURE");
                });

        // Different eventId with valid HMAC settles the PROCESSING payment -> SUCCESS
        String validEvtId = "evt_ok_" + UUID.randomUUID().toString().substring(0, 10);
        String validPayload = """
                {"eventId":"%s","eventType":"PAYMENT_SUCCEEDED","gatewayTxnId":"%s"}
                """.formatted(validEvtId, asyncTxnId).trim();
        String validSig = "sha256=" + sandboxGateway.computeHmacSha256(validPayload);

        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(false))
                .andExpect(jsonPath("$.data.status").value("PROCESSED"));

        mockMvc.perform(get("/api/v1/payments/" + asyncPaymentId)
                        .header("Authorization", "Bearer " + f.tokenA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        // Duplicate webhook delivery returns duplicate=true idempotently
        mockMvc.perform(post("/api/v1/payment-webhooks/SANDBOX")
                        .header("X-Webhook-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(true));
    }

    @Test
    void invoiceCancellationCreditNoteAndCsvReconciliationMismatchDuplicateResolution() throws Exception {
        TenantFixture f = bootstrapTwoTenants();

        // Create two settled orders so reconciliation sees 1 matched and 1 missing_internal (or mismatch)
        OrderResponse orderMatched = createAndConfirmOrder(f, 1); // $110.00
        OrderResponse orderMissingFromStmt = createAndConfirmOrder(f, 2); // $220.00

        MvcResult pay1 = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "rec-p1-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(orderMatched.id(), "CARD", "tok_rec_11", "SANDBOX"))))
                .andExpect(status().isCreated())
                .andReturn();
        String txnMatched = objectMapper.readTree(pay1.getResponse().getContentAsString())
                .path("data").path("gatewayTxnId").asText();

        MvcResult pay2 = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .header("Idempotency-Key", "rec-p2-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InitiatePaymentRequest(orderMissingFromStmt.id(), "CARD", "tok_rec_22", "SANDBOX"))))
                .andExpect(status().isCreated())
                .andReturn();
        String txnMismatchCandidate = objectMapper.readTree(pay2.getResponse().getContentAsString())
                .path("data").path("gatewayTxnId").asText();

        // Cancel invoice for orderMatched and verify credit note is attached
        MvcResult invSearch = mockMvc.perform(get("/api/v1/invoices")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .param("search", String.valueOf(orderMatched.id())))
                .andExpect(status().isOk())
                .andReturn();
        long invId = objectMapper.readTree(invSearch.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();

        mockMvc.perform(post("/api/v1/invoices/" + invId + "/cancel")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelInvoiceRequest("Billing address correction"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.creditNotes.length()").value(1));

        // Upload CSV statement with:
        // 1) exact match for txnMatched ($110.00)
        // 2) duplicate row for txnMatched
        // 3) amount mismatch for txnMismatchCandidate ($199.00 instead of $220.00)
        // 4) unknown external txnId ("SBX-UNKNOWN-999")
        String csv = String.join("\n",
                "external_txn_id,order_ref,amount,currency,txn_date",
                txnMatched + "," + orderMatched.orderNumber() + ",110.00,USD," + LocalDate.now(),
                txnMatched + "," + orderMatched.orderNumber() + ",110.00,USD," + LocalDate.now(),
                txnMismatchCandidate + "," + orderMissingFromStmt.orderNumber() + ",199.00,USD," + LocalDate.now(),
                "SBX-UNKNOWN-999,EXT-ORDER-77,45.00,USD," + LocalDate.now()
        );
        MockMultipartFile file = new MockMultipartFile(
                "file", "bank-statement.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        MvcResult recRes = mockMvc.perform(multipart("/api/v1/reconciliation/import")
                        .file(file)
                        .header("Authorization", "Bearer " + f.tokenA()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.matchedCount").value(1))
                .andExpect(jsonPath("$.data.duplicateCount").value(1))
                .andExpect(jsonPath("$.data.amountMismatchCount").value(1))
                .andExpect(jsonPath("$.data.unmatchedExternalCount").value(1))
                .andReturn();

        JsonNode report = objectMapper.readTree(recRes.getResponse().getContentAsString()).path("data");
        long batchId = report.path("batch").path("id").asLong();
        long mismatchRecordId = -1L;
        for (JsonNode rec : report.path("records")) {
            if ("AMOUNT_MISMATCH".equals(rec.path("matchStatus").asText())) {
                mismatchRecordId = rec.path("id").asLong();
                break;
            }
        }
        assertThat(mismatchRecordId).isPositive();

        // Org B cannot inspect Org A reconciliation batch or resolve Org A exception
        mockMvc.perform(get("/api/v1/reconciliation/batches/" + batchId + "/report")
                        .header("Authorization", "Bearer " + f.tokenB()))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/reconciliation/records/" + mismatchRecordId + "/resolve")
                        .header("Authorization", "Bearer " + f.tokenB())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResolveRecordRequest("Unauthorized"))))
                .andExpect(status().isNotFound());

        // Org A resolves the mismatch exception
        mockMvc.perform(patch("/api/v1/reconciliation/records/" + mismatchRecordId + "/resolve")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResolveRecordRequest("Bank fee $21.00 confirmed against gateway settlement"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matchStatus").value("RESOLVED"));

        // Also test JSON import creating UNMATCHED_INTERNAL for payments not included
        ImportStatementJsonRequest jsonReq = new ImportStatementJsonRequest(
                "gateway-json.csv",
                List.of(new StatementRowInput("SBX-EXT-ONLY-1", "ORD-X", new BigDecimal("15.00"), "USD", LocalDate.now()))
        );
        mockMvc.perform(post("/api/v1/reconciliation/import-json")
                        .header("Authorization", "Bearer " + f.tokenA())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(jsonReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.unmatchedExternalCount").value(1))
                .andExpect(jsonPath("$.data.unmatchedInternalCount").value(2));
    }
}
