package com.flowops360.modules.tenant.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "tenant_configurations")
public class TenantConfiguration extends BaseTenantEntity {

    @Column(name = "reservation_ttl_minutes", nullable = false)
    private int reservationTtlMinutes = 30;

    @Column(name = "order_expiry_minutes", nullable = false)
    private int orderExpiryMinutes = 60;

    @Column(name = "default_tax_rate", nullable = false, precision = 6, scale = 4)
    private BigDecimal defaultTaxRate = BigDecimal.ZERO;

    @Column(name = "allow_backorders", nullable = false)
    private boolean allowBackorders = false;

    @Column(name = "auto_split_warehouses", nullable = false)
    private boolean autoSplitWarehouses = true;

    @Column(name = "invoice_prefix", nullable = false, length = 16)
    private String invoicePrefix = "INV";

    protected TenantConfiguration() {
    }

    public TenantConfiguration(Long organizationId) {
        setOrganizationId(organizationId);
    }

    public void updateSettings(int reservationTtlMinutes, int orderExpiryMinutes, BigDecimal defaultTaxRate,
                               boolean allowBackorders, boolean autoSplitWarehouses, String invoicePrefix) {
        this.reservationTtlMinutes = reservationTtlMinutes;
        this.orderExpiryMinutes = orderExpiryMinutes;
        this.defaultTaxRate = defaultTaxRate;
        this.allowBackorders = allowBackorders;
        this.autoSplitWarehouses = autoSplitWarehouses;
        if (invoicePrefix != null && !invoicePrefix.isBlank()) {
            this.invoicePrefix = invoicePrefix.trim().toUpperCase();
        }
    }

    public int getReservationTtlMinutes() { return reservationTtlMinutes; }
    public int getOrderExpiryMinutes() { return orderExpiryMinutes; }
    public BigDecimal getDefaultTaxRate() { return defaultTaxRate; }
    public boolean isAllowBackorders() { return allowBackorders; }
    public boolean isAutoSplitWarehouses() { return autoSplitWarehouses; }
    public String getInvoicePrefix() { return invoicePrefix; }
}
