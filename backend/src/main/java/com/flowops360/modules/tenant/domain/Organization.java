package com.flowops360.modules.tenant.domain;

import com.flowops360.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "organizations")
public class Organization extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "tax_id", length = 64)
    private String taxId;

    @Column(name = "contact_email", nullable = false, length = 180)
    private String contactEmail;

    @Column(name = "base_currency", nullable = false, length = 3)
    private String baseCurrency = "INR";

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone = "Asia/Kolkata";

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    protected Organization() {
    }

    public Organization(String code, String name, String contactEmail, String baseCurrency) {
        this.code = code;
        this.name = name;
        this.contactEmail = contactEmail;
        this.baseCurrency = baseCurrency != null ? baseCurrency : "INR";
        this.timezone = "Asia/Kolkata";
        this.status = "ACTIVE";
    }

    public void updateProfile(String name, String taxId, String contactEmail, String baseCurrency, String timezone) {
        this.name = name;
        this.taxId = taxId;
        this.contactEmail = contactEmail;
        if (baseCurrency != null && !baseCurrency.isBlank()) {
            this.baseCurrency = baseCurrency.toUpperCase();
        }
        if (timezone != null && !timezone.isBlank()) {
            this.timezone = timezone;
        }
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getTaxId() { return taxId; }
    public String getContactEmail() { return contactEmail; }
    public String getBaseCurrency() { return baseCurrency; }
    public String getTimezone() { return timezone; }
    public String getStatus() { return status; }
}
