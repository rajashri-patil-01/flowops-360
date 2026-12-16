package com.flowops360.modules.procurement.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "suppliers")
public class Supplier extends BaseTenantEntity {

    @Column(name = "code", nullable = false, length = 48)
    private String code;

    @Column(name = "name", nullable = false, length = 180)
    private String name;

    @Column(name = "contact_name", length = 150)
    private String contactName;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    @Column(name = "lead_time_days", nullable = false)
    private int leadTimeDays = 7;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "ACTIVE";

    protected Supplier() {
    }

    public Supplier(Long organizationId, String code, String name, String contactName,
                    String email, String phone, int leadTimeDays) {
        setOrganizationId(organizationId);
        this.code = code;
        this.name = name;
        this.contactName = contactName;
        this.email = email;
        this.phone = phone;
        this.leadTimeDays = leadTimeDays;
        this.status = "ACTIVE";
    }

    public void updateDetails(String name, String contactName, String email,
                              String phone, int leadTimeDays, String status) {
        this.name = name;
        this.contactName = contactName;
        this.email = email;
        this.phone = phone;
        this.leadTimeDays = leadTimeDays;
        if (status != null && !status.isBlank()) {
            this.status = status.trim().toUpperCase();
        }
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getContactName() { return contactName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public String getStatus() { return status; }
}
