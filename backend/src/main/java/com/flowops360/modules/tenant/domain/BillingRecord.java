package com.flowops360.modules.tenant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "billing_history")
public class BillingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "invoice_reference", nullable = false, unique = true, length = 64)
    private String invoiceReference;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "USD";

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "billing_provider", nullable = false, length = 48)
    private String billingProvider = "SANDBOX";

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "billed_at", nullable = false)
    private Instant billedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected BillingRecord() {
    }

    public BillingRecord(
            Long organizationId,
            Long subscriptionId,
            String invoiceReference,
            BigDecimal amount,
            String currency,
            String status,
            String billingProvider,
            String description,
            Instant billedAt,
            Instant paidAt
    ) {
        this.organizationId = organizationId;
        this.subscriptionId = subscriptionId;
        this.invoiceReference = invoiceReference;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.billingProvider = billingProvider;
        this.description = description;
        this.billedAt = billedAt;
        this.paidAt = paidAt;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getSubscriptionId() { return subscriptionId; }
    public String getInvoiceReference() { return invoiceReference; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public String getBillingProvider() { return billingProvider; }
    public String getDescription() { return description; }
    public Instant getBilledAt() { return billedAt; }
    public Instant getPaidAt() { return paidAt; }
    public Instant getCreatedAt() { return createdAt; }
}
