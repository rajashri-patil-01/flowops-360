package com.flowops360.modules.payment.application;

import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.StockReservation;
import com.flowops360.modules.inventory.infrastructure.StockReservationRepository;
import com.flowops360.modules.invoice.application.InvoiceService;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.order.domain.OrderStatusHistory;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.modules.order.infrastructure.OrderStatusHistoryRepository;
import com.flowops360.modules.payment.application.dto.PaymentDtos.InitiatePaymentRequest;
import com.flowops360.modules.payment.application.dto.PaymentDtos.PaymentResponse;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort.GatewayChargeRequest;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort.GatewayChargeResult;
import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentAttempt;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.modules.payment.infrastructure.PaymentAttemptRepository;
import com.flowops360.modules.payment.infrastructure.PaymentRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.idempotency.IdempotencyService;
import com.flowops360.shared.infrastructure.observability.FlowOpsMetrics;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class PaymentService {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(15);

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderHistoryRepository;
    private final StockReservationRepository stockReservationRepository;
    private final PaymentGatewayPort paymentGateway;
    private final InvoiceService invoiceService;
    private final IdempotencyService idempotencyService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private FlowOpsMetrics metrics;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAttemptRepository attemptRepository,
            OrderRepository orderRepository,
            OrderStatusHistoryRepository orderHistoryRepository,
            StockReservationRepository stockReservationRepository,
            PaymentGatewayPort paymentGateway,
            InvoiceService invoiceService,
            IdempotencyService idempotencyService,
            AuditService auditService,
            OutboxService outboxService
    ) {
        this.paymentRepository = paymentRepository;
        this.attemptRepository = attemptRepository;
        this.orderRepository = orderRepository;
        this.orderHistoryRepository = orderHistoryRepository;
        this.stockReservationRepository = stockReservationRepository;
        this.paymentGateway = paymentGateway;
        this.invoiceService = invoiceService;
        this.idempotencyService = idempotencyService;
        this.auditService = auditService;
        this.outboxService = outboxService;
    }

    @Autowired(required = false)
    public void setMetrics(FlowOpsMetrics metrics) {
        this.metrics = metrics;
    }

    @Transactional
    public PaymentResponse initiatePayment(Long orgId, String idempotencyKey, InitiatePaymentRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("Idempotency-Key header is required for payment initiation");
        }
        return idempotencyService.executeIdempotent(
                orgId,
                idempotencyKey,
                "POST",
                "/api/v1/payments",
                request,
                PaymentResponse.class,
                () -> initiatePaymentInternal(orgId, idempotencyKey, request)
        );
    }

    private PaymentResponse initiatePaymentInternal(Long orgId, String idempotencyKey, InitiatePaymentRequest request) {
        Order order = orderRepository.findWithItemsByIdAndOrganizationId(request.orderId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", request.orderId()));

        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessException("Payments can only be initiated for CONFIRMED orders (current="
                    + order.getStatus() + ")");
        }
        if ("PAID".equalsIgnoreCase(order.getPaymentStatus())) {
            throw new ConflictException("Order is already paid: " + order.getOrderNumber());
        }

        List<Payment> existingForOrder = paymentRepository.findByOrganizationIdAndOrderIdOrderByCreatedAtDesc(orgId, order.getId());
        boolean alreadySettledOrInFlight = existingForOrder.stream()
                .anyMatch(p -> p.getStatus() == PaymentStatus.SUCCESS || p.getStatus() == PaymentStatus.PROCESSING);
        if (alreadySettledOrInFlight) {
            throw new ConflictException("An active or completed payment already exists for order " + order.getOrderNumber());
        }

        String provider = (request.gatewayProvider() != null && !request.gatewayProvider().isBlank())
                ? request.gatewayProvider().trim().toUpperCase()
                : paymentGateway.providerName();

        Payment payment = new Payment(
                orgId,
                order.getId(),
                idempotencyKey,
                provider,
                request.paymentMethodType().trim().toUpperCase(),
                maskToken(request.paymentToken()),
                order.getCurrency(),
                order.getTotalAmount(),
                Instant.now().plus(PAYMENT_TIMEOUT)
        );
        Payment saved = paymentRepository.saveAndFlush(payment);
        return executeAttempt(orgId, saved, order, request.paymentToken(), 1, idempotencyKey);
    }

    @Transactional
    public PaymentResponse retryPayment(Long orgId, Long paymentId, String paymentToken) {
        Payment payment = paymentRepository.findByIdAndOrganizationIdForUpdate(paymentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));

        if (payment.getStatus() != PaymentStatus.FAILED && payment.getStatus() != PaymentStatus.PENDING) {
            throw new BusinessException("Only FAILED or PENDING payments can be retried (current=" + payment.getStatus() + ")");
        }

        List<PaymentAttempt> existingAttempts = attemptRepository
                .findByOrganizationIdAndPaymentIdOrderByAttemptNumberAsc(orgId, payment.getId());
        int nextAttempt = existingAttempts.size() + 1;
        if (nextAttempt > MAX_ATTEMPTS) {
            throw new BusinessException("Maximum payment retry attempts (" + MAX_ATTEMPTS + ") exceeded");
        }

        Order order = orderRepository.findWithItemsByIdAndOrganizationId(payment.getOrderId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", payment.getOrderId()));
        if ("PAID".equalsIgnoreCase(order.getPaymentStatus())) {
            throw new ConflictException("Order is already paid");
        }

        String attemptIdemKey = payment.getIdempotencyKey() + "-retry-" + nextAttempt;
        return executeAttempt(orgId, payment, order, paymentToken, nextAttempt, attemptIdemKey);
    }

    @Transactional
    public void handleWebhookOutcome(Long orgId, Payment payment, boolean succeeded,
                                     String gatewayTxnId, String failureCode, String failureReason) {
        if (payment.getStatus() == PaymentStatus.SUCCESS
                || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            return;
        }
        Order order = orderRepository.findWithItemsByIdAndOrganizationId(payment.getOrderId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", payment.getOrderId()));

        if (succeeded) {
            completePaymentSettlement(orgId, payment, order, gatewayTxnId);
        } else {
            payment.markFailed(failureCode != null ? failureCode : "GATEWAY_FAILED",
                    failureReason != null ? failureReason : "Async gateway webhook reported failure");
            paymentRepository.save(payment);
            if (metrics != null) {
                metrics.recordPaymentFailed();
            }
            outboxService.publish(orgId, "PAYMENT", payment.getId(), "PaymentFailed", "payment.failed",
                    Map.of("paymentId", payment.getId(), "orderId", order.getId(), "reason", payment.getFailureReason()));
        }
    }

    @Transactional
    public PaymentResponse cancelPayment(Long orgId, Long paymentId, String reason) {
        Payment payment = paymentRepository.findByIdAndOrganizationIdForUpdate(paymentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        payment.markCancelled(reason);
        Payment saved = paymentRepository.save(payment);
        auditService.record("PAYMENT_CANCELLED", "PAYMENT", saved.getId(), null, Map.of("reason", reason));
        List<PaymentAttempt> attempts = attemptRepository
                .findByOrganizationIdAndPaymentIdOrderByAttemptNumberAsc(orgId, saved.getId());
        return PaymentResponse.from(saved, attempts);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long orgId, Long paymentId) {
        Payment payment = paymentRepository.findByIdAndOrganizationId(paymentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        List<PaymentAttempt> attempts = attemptRepository
                .findByOrganizationIdAndPaymentIdOrderByAttemptNumberAsc(orgId, paymentId);
        return PaymentResponse.from(payment, attempts);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> search(Long orgId, PaymentStatus status, Long orderId, String search, Pageable pageable) {
        String normalized = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<PaymentResponse> page = paymentRepository.search(orgId, status, orderId, normalized, pageable)
                .map(p -> PaymentResponse.from(p, List.of()));
        return PageResponse.from(page);
    }

    private PaymentResponse executeAttempt(Long orgId, Payment payment, Order order,
                                           String paymentToken, int attemptNumber, String attemptIdemKey) {
        PaymentAttempt attempt = new PaymentAttempt(
                orgId,
                payment.getId(),
                attemptNumber,
                payment.getGatewayProvider(),
                payment.getPaymentMethodType(),
                PaymentStatus.PROCESSING,
                Instant.now().plus(PAYMENT_TIMEOUT)
        );
        attempt = attemptRepository.save(attempt);

        GatewayChargeResult result = paymentGateway.initiateCharge(new GatewayChargeRequest(
                orgId, payment.getId(), attemptIdemKey, payment.getPaymentMethodType(),
                paymentToken, payment.getRequestedAmount(), payment.getCurrency()));

        if (result.immediateSuccess()) {
            attempt.markResult(PaymentStatus.SUCCESS, result.gatewayTxnId(), null, null);
            attemptRepository.save(attempt);
            completePaymentSettlement(orgId, payment, order, result.gatewayTxnId());
        } else if (result.pendingAsync()) {
            payment.markProcessing(result.gatewayTxnId());
            paymentRepository.save(payment);
            attempt.markResult(PaymentStatus.PROCESSING, result.gatewayTxnId(), null, null);
            attemptRepository.save(attempt);
        } else {
            payment.markFailed(result.failureCode(), result.failureReason());
            paymentRepository.save(payment);
            attempt.markResult(PaymentStatus.FAILED, result.gatewayTxnId(), result.failureCode(), result.failureReason());
            attemptRepository.save(attempt);

            order.markPaymentStatus("FAILED");
            orderRepository.save(order);
            if (metrics != null) {
                metrics.recordPaymentFailed();
            }
            outboxService.publish(orgId, "PAYMENT", payment.getId(), "PaymentFailed", "payment.failed",
                    Map.of("paymentId", payment.getId(), "orderId", order.getId(),
                            "failureCode", result.failureCode() != null ? result.failureCode() : "DECLINED"));
        }

        List<PaymentAttempt> attempts = attemptRepository
                .findByOrganizationIdAndPaymentIdOrderByAttemptNumberAsc(orgId, payment.getId());
        return PaymentResponse.from(payment, attempts);
    }

    private void completePaymentSettlement(Long orgId, Payment payment, Order order, String gatewayTxnId) {
        payment.markSuccess(gatewayTxnId, payment.getRequestedAmount());
        Payment saved = paymentRepository.save(payment);

        order.markPaymentStatus("PAID");
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            OrderStatus prev = order.getStatus();
            order.transitionTo(OrderStatus.PROCESSING);
            orderHistoryRepository.save(new OrderStatusHistory(
                    orgId, order.getId(), prev, OrderStatus.PROCESSING,
                    "Payment settled (" + saved.getGatewayTxnId() + ")", TenantContext.getUserId()));
        }
        orderRepository.save(order);

        List<StockReservation> reservations = stockReservationRepository
                .findByOrganizationIdAndOrderIdAndStatusOrderByWarehouseIdAscProductIdAsc(
                        orgId, order.getId(), ReservationStatus.ACTIVE);
        for (StockReservation res : reservations) {
            res.markCommitted();
            stockReservationRepository.save(res);
        }

        invoiceService.generateForPaidOrder(orgId, order.getId(), saved.getId());

        auditService.record("PAYMENT_SUCCEEDED", "PAYMENT", saved.getId(), null,
                Map.of("orderId", order.getId(), "gatewayTxnId", saved.getGatewayTxnId(),
                        "capturedAmount", saved.getCapturedAmount()));
        outboxService.publish(orgId, "PAYMENT", saved.getId(), "PaymentSucceeded", "payment.succeeded",
                Map.of("paymentId", saved.getId(), "orderId", order.getId(),
                        "amount", saved.getCapturedAmount(), "currency", saved.getCurrency()));
        if (metrics != null) {
            metrics.recordPaymentSucceeded();
        }
    }

    private String maskToken(String token) {
        if (token == null || token.length() <= 6) {
            return "****";
        }
        return token.substring(0, 4) + "****" + token.substring(token.length() - 4);
    }
}
