package com.flowops360.modules.reconciliation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "reconciliation_records")
public class ReconciliationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "matched_payment_id")
    private Long matchedPaymentId;

    @Column(name = "external_txn_id", nullable = false, length = 128)
    private String externalTxnId;

    @Column(name = "external_order_ref", length = 128)
    private String externalOrderRef;

    @Column(name = "external_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal externalAmount;

    @Column(name = "internal_amount", precision = 15, scale = 2)
    private BigDecimal internalAmount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "USD";

    @Column(name = "external_currency", nullable = false, length = 3)
    private String externalCurrency = "USD";

    @Column(name = "external_txn_date")
    private LocalDate externalTxnDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 32)
    private ReconciliationMatchStatus matchStatus;

    @Column(name = "discrepancy_type", length = 48)
    private String discrepancyType;

    @Column(name = "resolution_notes", length = 500)
    private String resolutionNotes;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ReconciliationRecord() {
    }

    public ReconciliationRecord(Long organizationId, Long batchId, Long matchedPaymentId, String externalTxnId,
                                String externalOrderRef, BigDecimal externalAmount, BigDecimal internalAmount,
                                String currency, String externalCurrency, LocalDate externalTxnDate,
                                ReconciliationMatchStatus matchStatus, String discrepancyType) {
        this.organizationId = organizationId;
        this.batchId = batchId;
        this.matchedPaymentId = matchedPaymentId;
        this.externalTxnId = externalTxnId;
        this.externalOrderRef = externalOrderRef;
        this.externalAmount = externalAmount;
        this.internalAmount = internalAmount;
        this.currency = currency != null ? currency.toUpperCase() : "USD";
        this.externalCurrency = externalCurrency != null ? externalCurrency.toUpperCase() : "USD";
        this.externalTxnDate = externalTxnDate;
        this.matchStatus = matchStatus;
        this.discrepancyType = discrepancyType;
        this.createdAt = Instant.now();
    }

    public void resolve(Long userId, String notes) {
        this.matchStatus = ReconciliationMatchStatus.RESOLVED;
        this.resolutionNotes = notes;
        this.resolvedBy = userId;
        this.resolvedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getBatchId() { return batchId; }
    public Long getMatchedPaymentId() { return matchedPaymentId; }
    public String getExternalTxnId() { return externalTxnId; }
    public String getExternalOrderRef() { return externalOrderRef; }
    public BigDecimal getExternalAmount() { return externalAmount; }
    public BigDecimal getInternalAmount() { return internalAmount; }
    public String getCurrency() { return currency; }
    public String getExternalCurrency() { return externalCurrency; }
    public LocalDate getExternalTxnDate() { return externalTxnDate; }
    public ReconciliationMatchStatus getMatchStatus() { return matchStatus; }
    public String getDiscrepancyType() { return discrepancyType; }
    public String getResolutionNotes() { return resolutionNotes; }
    public Long getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
