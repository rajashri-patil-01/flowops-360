package com.flowops360.modules.invoice.domain;

import com.flowops360.shared.exception.BusinessException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Immutable financial invoice snapshot. Corrections must occur via CreditNote rather than mutating amounts.
 */
@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "invoice_number", nullable = false, updatable = false, length = 64)
    private String invoiceNumber;

    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "subtotal_amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal subtotalAmount;

    @Column(name = "discount_amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "tax_amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "total_amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private InvoiceStatus status = InvoiceStatus.PAID;

    @Column(name = "billing_snapshot", columnDefinition = "json", updatable = false)
    private String billingSnapshot;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "due_at", updatable = false)
    private Instant dueAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InvoiceItem> items = new ArrayList<>();

    protected Invoice() {
    }

    public Invoice(Long organizationId, Long orderId, Long paymentId, String invoiceNumber,
                   String currency, BigDecimal subtotalAmount, BigDecimal discountAmount,
                   BigDecimal taxAmount, BigDecimal totalAmount, String billingSnapshot,
                   Instant issuedAt, Instant dueAt) {
        this.organizationId = organizationId;
        this.orderId = orderId;
        this.paymentId = paymentId;
        this.invoiceNumber = invoiceNumber;
        this.currency = currency;
        this.subtotalAmount = subtotalAmount;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.totalAmount = totalAmount;
        this.billingSnapshot = billingSnapshot;
        this.status = InvoiceStatus.PAID;
        this.issuedAt = issuedAt;
        this.dueAt = dueAt;
        this.createdAt = Instant.now();
    }

    public void markCancelled(String reason) {
        if (this.status == InvoiceStatus.CANCELLED) {
            throw new BusinessException("Invoice is already cancelled");
        }
        this.status = InvoiceStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancellationReason = reason;
    }

    public void markPartiallyCredited() {
        if (this.status != InvoiceStatus.CANCELLED) {
            this.status = InvoiceStatus.PARTIALLY_CREDITED;
        }
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getOrderId() { return orderId; }
    public Long getPaymentId() { return paymentId; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public String getCurrency() { return currency; }
    public BigDecimal getSubtotalAmount() { return subtotalAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public InvoiceStatus getStatus() { return status; }
    public String getBillingSnapshot() { return billingSnapshot; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getDueAt() { return dueAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public List<InvoiceItem> getItems() { return items; }
}
