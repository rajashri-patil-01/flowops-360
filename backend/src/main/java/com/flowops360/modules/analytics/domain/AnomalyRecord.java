package com.flowops360.modules.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "anomaly_records")
public class AnomalyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "anomaly_type", nullable = false, length = 48)
    private String anomalyType;

    @Column(name = "severity", nullable = false, length = 24)
    private String severity;

    @Column(name = "score", nullable = false, precision = 6, scale = 3)
    private BigDecimal score;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "PENDING_REVIEW";

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "review_notes", length = 500)
    private String reviewNotes;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected AnomalyRecord() {
    }

    public AnomalyRecord(
            Long organizationId, String sourceType, Long sourceId, String anomalyType,
            String severity, BigDecimal score, String reason
    ) {
        this.organizationId = organizationId;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.anomalyType = anomalyType;
        this.severity = severity;
        this.score = score;
        this.reason = reason;
        this.status = "PENDING_REVIEW";
        this.createdAt = Instant.now();
    }

    public void resolve(String nextStatus, Long userId, String notes) {
        this.status = nextStatus;
        this.reviewedBy = userId;
        this.reviewNotes = notes;
        this.reviewedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public String getAnomalyType() { return anomalyType; }
    public String getSeverity() { return severity; }
    public BigDecimal getScore() { return score; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Long getReviewedBy() { return reviewedBy; }
    public String getReviewNotes() { return reviewNotes; }
    public Instant getReviewedAt() { return reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
