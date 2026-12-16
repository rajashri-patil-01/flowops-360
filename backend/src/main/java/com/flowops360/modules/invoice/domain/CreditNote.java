package com.flowops360.modules.invoice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "credit_notes")
public class CreditNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "invoice_id", nullable = false)
    private Long invoiceId;

    @Column(name = "refund_id")
    private Long refundId;

    @Column(name = "credit_note_number", nullable = false, length = 64)
    private String creditNoteNumber;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "USD";

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ISSUED";

    @Column(name = "issued_by")
    private Long issuedBy;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt = Instant.now();

    protected CreditNote() {
    }

    public CreditNote(Long organizationId, Long invoiceId, Long refundId, String creditNoteNumber,
                      BigDecimal amount, String currency, String reason, Long issuedBy) {
        this.organizationId = organizationId;
        this.invoiceId = invoiceId;
        this.refundId = refundId;
        this.creditNoteNumber = creditNoteNumber;
        this.amount = amount;
        this.currency = currency;
        this.reason = reason;
        this.status = "ISSUED";
        this.issuedBy = issuedBy;
        this.issuedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getInvoiceId() { return invoiceId; }
    public Long getRefundId() { return refundId; }
    public String getCreditNoteNumber() { return creditNoteNumber; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
}
