package com.flowops360.modules.invoice.application.dto;

import com.flowops360.modules.invoice.domain.CreditNote;
import com.flowops360.modules.invoice.domain.Invoice;
import com.flowops360.modules.invoice.domain.InvoiceItem;
import com.flowops360.modules.invoice.domain.InvoiceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record CancelInvoiceRequest(
            @NotBlank @Size(max = 255) String reason
    ) {
    }

    public record InvoiceItemResponse(
            Long id,
            Long orderItemId,
            String sku,
            String description,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
        public static InvoiceItemResponse from(InvoiceItem item) {
            return new InvoiceItemResponse(
                    item.getId(),
                    item.getOrderItemId(),
                    item.getSku(),
                    item.getDescription(),
                    item.getQuantity(),
                    item.getUnitPrice(),
                    item.getDiscountAmount(),
                    item.getTaxAmount(),
                    item.getLineTotal()
            );
        }
    }

    public record CreditNoteResponse(
            Long id,
            Long invoiceId,
            Long refundId,
            String creditNoteNumber,
            BigDecimal amount,
            String currency,
            String reason,
            String status,
            Instant issuedAt
    ) {
        public static CreditNoteResponse from(CreditNote cn) {
            return new CreditNoteResponse(
                    cn.getId(),
                    cn.getInvoiceId(),
                    cn.getRefundId(),
                    cn.getCreditNoteNumber(),
                    cn.getAmount(),
                    cn.getCurrency(),
                    cn.getReason(),
                    cn.getStatus(),
                    cn.getIssuedAt()
            );
        }
    }

    public record InvoiceResponse(
            Long id,
            Long organizationId,
            Long orderId,
            Long paymentId,
            String invoiceNumber,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            InvoiceStatus status,
            String billingSnapshot,
            Instant issuedAt,
            Instant dueAt,
            Instant cancelledAt,
            String cancellationReason,
            List<InvoiceItemResponse> items,
            List<CreditNoteResponse> creditNotes
    ) {
        public static InvoiceResponse from(Invoice inv, List<CreditNote> notes, boolean includeDetails) {
            return new InvoiceResponse(
                    inv.getId(),
                    inv.getOrganizationId(),
                    inv.getOrderId(),
                    inv.getPaymentId(),
                    inv.getInvoiceNumber(),
                    inv.getCurrency(),
                    inv.getSubtotalAmount(),
                    inv.getDiscountAmount(),
                    inv.getTaxAmount(),
                    inv.getTotalAmount(),
                    inv.getStatus(),
                    inv.getBillingSnapshot(),
                    inv.getIssuedAt(),
                    inv.getDueAt(),
                    inv.getCancelledAt(),
                    inv.getCancellationReason(),
                    includeDetails ? inv.getItems().stream().map(InvoiceItemResponse::from).toList() : List.of(),
                    includeDetails && notes != null ? notes.stream().map(CreditNoteResponse::from).toList() : List.of()
            );
        }
    }
}
