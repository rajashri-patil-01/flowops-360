package com.flowops360.modules.reconciliation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "reconciliation_batches")
public class ReconciliationBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "batch_reference", nullable = false, length = 64)
    private String batchReference;

    @Column(name = "source_filename", length = 255)
    private String sourceFilename;

    @Column(name = "total_records", nullable = false)
    private int totalRecords = 0;

    @Column(name = "matched_count", nullable = false)
    private int matchedCount = 0;

    @Column(name = "discrepancy_count", nullable = false)
    private int discrepancyCount = 0;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "IMPORTED";

    @Column(name = "imported_by", nullable = false)
    private Long importedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ReconciliationBatch() {
    }

    public ReconciliationBatch(Long organizationId, String batchReference, String sourceFilename, Long importedBy) {
        this.organizationId = organizationId;
        this.batchReference = batchReference;
        this.sourceFilename = sourceFilename;
        this.importedBy = importedBy;
        this.status = "IMPORTED";
        this.createdAt = Instant.now();
    }

    public void updateSummary(int totalRecords, int matchedCount, int discrepancyCount) {
        this.totalRecords = totalRecords;
        this.matchedCount = matchedCount;
        this.discrepancyCount = discrepancyCount;
        this.status = discrepancyCount == 0 ? "RECONCILED" : "COMPLETED_WITH_EXCEPTIONS";
    }

    public void decrementDiscrepancy() {
        if (this.discrepancyCount > 0) {
            this.discrepancyCount -= 1;
        }
        if (this.discrepancyCount == 0) {
            this.status = "RECONCILED";
        }
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getBatchReference() { return batchReference; }
    public String getSourceFilename() { return sourceFilename; }
    public int getTotalRecords() { return totalRecords; }
    public int getMatchedCount() { return matchedCount; }
    public int getDiscrepancyCount() { return discrepancyCount; }
    public String getStatus() { return status; }
    public Long getImportedBy() { return importedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
