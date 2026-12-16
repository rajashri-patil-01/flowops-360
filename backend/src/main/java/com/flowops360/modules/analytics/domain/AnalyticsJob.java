package com.flowops360.modules.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "analytics_jobs")
public class AnalyticsJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "job_type", nullable = false, length = 48)
    private String jobType;

    @Column(name = "status", nullable = false, length = 24)
    private String status;

    @Column(name = "triggered_by")
    private Long triggeredBy;

    @Column(name = "summary_json", columnDefinition = "json")
    private String summaryJson;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AnalyticsJob() {
    }

    public AnalyticsJob(Long organizationId, String jobType, Long triggeredBy) {
        this.organizationId = organizationId;
        this.jobType = jobType;
        this.status = "RUNNING";
        this.triggeredBy = triggeredBy;
        this.startedAt = Instant.now();
    }

    public void markCompleted(String summaryJson) {
        this.status = "COMPLETED";
        this.summaryJson = summaryJson;
        this.completedAt = Instant.now();
    }

    public void markFailed(String error) {
        this.status = "FAILED";
        this.errorMessage = error != null && error.length() > 490 ? error.substring(0, 490) : error;
        this.completedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getJobType() { return jobType; }
    public String getStatus() { return status; }
    public String getSummaryJson() { return summaryJson; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
