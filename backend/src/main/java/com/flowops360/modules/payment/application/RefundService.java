package com.flowops360.modules.payment.application;

import com.flowops360.modules.invoice.application.InvoiceService;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.modules.payment.application.dto.RefundDtos.CreateRefundRequest;
import com.flowops360.modules.payment.application.dto.RefundDtos.RefundResponse;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort.GatewayRefundRequest;
import com.flowops360.modules.payment.application.port.PaymentGatewayPort.GatewayRefundResult;
import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.modules.payment.domain.Refund;
import com.flowops360.modules.payment.domain.RefundStatus;
import com.flowops360.modules.payment.infrastructure.PaymentRepository;
import com.flowops360.modules.payment.infrastructure.RefundRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.idempotency.IdempotencyService;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class RefundService {

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PaymentGatewayPort paymentGateway;
    private final InvoiceService invoiceService;
    private final IdempotencyService idempotencyService;
    private final AuditService auditService;
    private final OutboxService outboxService;

    public RefundService(
            RefundRepository refundRepository,
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            PaymentGatewayPort paymentGateway,
            InvoiceService invoiceService,
            IdempotencyService idempotencyService,
            AuditService auditService,
            OutboxService outboxService
    ) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.paymentGateway = paymentGateway;
        this.invoiceService = invoiceService;
        this.idempotencyService = idempotencyService;
        this.auditService = auditService;
        this.outboxService = outboxService;
    }

    @Transactional
    public RefundResponse requestRefund(Long orgId, String idempotencyKey, CreateRefundRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("Idempotency-Key header is required for refunds");
        }
        return idempotencyService.executeIdempotent(
                orgId,
                idempotencyKey,
                "POST",
                "/api/v1/refunds",
                request,
                RefundResponse.class,
                () -> requestRefundInternal(orgId, idempotencyKey, request)
        );
    }

    private RefundResponse requestRefundInternal(Long orgId, String idempotencyKey, CreateRefundRequest request) {
        Payment payment = paymentRepository.findByIdAndOrganizationIdForUpdate(request.paymentId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", request.paymentId()));

        if (payment.getStatus() != PaymentStatus.SUCCESS && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new BusinessException("Refunds require a settled payment (current=" + payment.getStatus() + ")");
        }

        BigDecimal committedOrPending = refundRepository.sumActiveRefundsForPayment(
                orgId,
                payment.getId(),
                List.of(RefundStatus.PENDING_APPROVAL, RefundStatus.APPROVED, RefundStatus.COMPLETED)
        );
        BigDecimal availableForRefund = payment.getCapturedAmount().subtract(committedOrPending);
        if (request.amount().compareTo(availableForRefund) > 0) {
            throw new BusinessException("Requested refund (" + request.amount()
                    + ") exceeds remaining refundable amount (" + availableForRefund + ")");
        }

        Refund refund = new Refund(
                orgId,
                payment.getId(),
                request.returnId(),
                idempotencyKey,
                request.amount(),
                payment.getCurrency(),
                request.reason().trim()
        );
        Refund saved = refundRepository.saveAndFlush(refund);

        if (request.autoApprove()) {
            return approveAndExecuteRefund(orgId, saved.getId());
        }

        auditService.record("REFUND_REQUESTED", "REFUND", saved.getId(), null,
                Map.of("paymentId", payment.getId(), "amount", saved.getAmount()));
        return RefundResponse.from(saved);
    }

    @Transactional
    public RefundResponse approveAndExecuteRefund(Long orgId, Long refundId) {
        Refund refund = refundRepository.findByIdAndOrganizationId(refundId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Refund", refundId));
        Payment payment = paymentRepository.findByIdAndOrganizationIdForUpdate(refund.getPaymentId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", refund.getPaymentId()));

        GatewayRefundResult gwResult = paymentGateway.initiateRefund(new GatewayRefundRequest(
                orgId, payment.getGatewayTxnId(), refund.getIdempotencyKey(),
                refund.getAmount(), refund.getCurrency(), refund.getReason()));
        if (!gwResult.success()) {
            throw new BusinessException("Gateway refund failed: " + gwResult.failureReason());
        }

        payment.applyRefund(refund.getAmount());
        paymentRepository.save(payment);

        refund.approveAndComplete(TenantContext.getUserId(), gwResult.gatewayRefundId());
        Refund saved = refundRepository.save(refund);

        Order order = orderRepository.findWithItemsByIdAndOrganizationId(payment.getOrderId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", payment.getOrderId()));
        order.markPaymentStatus(payment.getStatus().name());
        orderRepository.save(order);

        invoiceService.recordRefundCreditNoteIfInvoiced(
                orgId, order.getId(), saved.getId(), saved.getAmount(), saved.getReason());

        auditService.record("REFUND_COMPLETED", "REFUND", saved.getId(), null,
                Map.of("paymentId", payment.getId(), "amount", saved.getAmount(),
                        "paymentStatus", payment.getStatus().name()));
        outboxService.publish(orgId, "REFUND", saved.getId(), "RefundCompleted", "refund.completed",
                Map.of("refundId", saved.getId(), "paymentId", payment.getId(),
                        "orderId", order.getId(), "amount", saved.getAmount()));

        return RefundResponse.from(saved);
    }

    @Transactional
    public RefundResponse rejectRefund(Long orgId, Long refundId, String reason) {
        Refund refund = refundRepository.findByIdAndOrganizationId(refundId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Refund", refundId));
        refund.reject(TenantContext.getUserId(), reason);
        Refund saved = refundRepository.save(refund);
        auditService.record("REFUND_REJECTED", "REFUND", saved.getId(), null, Map.of("reason", reason));
        return RefundResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> search(Long orgId, RefundStatus status, Long paymentId, Pageable pageable) {
        return PageResponse.from(refundRepository.search(orgId, status, paymentId, pageable).map(RefundResponse::from));
    }
}
