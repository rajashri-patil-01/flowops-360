package com.flowops360.modules.customer.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "customers")
public class Customer extends BaseTenantEntity {

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "customer_code", nullable = false, length = 48)
    private String customerCode;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(name = "company_name", length = 160)
    private String companyName;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    @Column(name = "credit_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "ACTIVE";

    protected Customer() {
    }

    public Customer(Long organizationId, String customerCode, String fullName, String email) {
        setOrganizationId(organizationId);
        this.customerCode = customerCode;
        this.fullName = fullName;
        this.email = email;
        this.status = "ACTIVE";
    }

    public void updateDetails(String fullName, String email, String companyName, String phone, String status) {
        this.fullName = fullName;
        this.email = email;
        this.companyName = companyName;
        this.phone = phone;
        if (status != null && !status.isBlank()) {
            this.status = status.trim().toUpperCase();
        }
    }

    public void setStatus(String status) { this.status = status; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getCustomerCode() { return customerCode; }
    public String getFullName() { return fullName; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getStatus() { return status; }
}
