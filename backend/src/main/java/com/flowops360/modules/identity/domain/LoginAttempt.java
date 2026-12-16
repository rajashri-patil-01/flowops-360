package com.flowops360.modules.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "login_attempts")
public class LoginAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "ip_address", nullable = false, length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "success", nullable = false)
    private boolean success;

    @Column(name = "failure_reason", length = 120)
    private String failureReason;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt = Instant.now();

    protected LoginAttempt() {
    }

    public LoginAttempt(Long organizationId, String email, String ipAddress, String userAgent,
                        boolean success, String failureReason) {
        this.organizationId = organizationId;
        this.email = email;
        this.ipAddress = ipAddress != null ? ipAddress : "unknown";
        this.userAgent = userAgent != null && userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent;
        this.success = success;
        this.failureReason = failureReason;
        this.attemptedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getEmail() { return email; }
    public boolean isSuccess() { return success; }
    public String getFailureReason() { return failureReason; }
    public Instant getAttemptedAt() { return attemptedAt; }
}
