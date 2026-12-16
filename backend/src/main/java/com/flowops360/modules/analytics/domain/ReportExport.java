package com.flowops360.modules.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "report_exports")
public class ReportExport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "report_type", nullable = false, length = 48)
    private String reportType;

    @Column(name = "export_format", nullable = false, length = 16)
    private String exportFormat;

    @Column(name = "filename", nullable = false, length = 180)
    private String filename;

    @Column(name = "parameters_json", columnDefinition = "json")
    private String parametersJson;

    @Column(name = "row_count", nullable = false)
    private int rowCount;

    @Column(name = "requested_by")
    private Long requestedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ReportExport() {
    }

    public ReportExport(Long organizationId, String reportType, String exportFormat, String filename,
                        String parametersJson, int rowCount, Long requestedBy) {
        this.organizationId = organizationId;
        this.reportType = reportType;
        this.exportFormat = exportFormat;
        this.filename = filename;
        this.parametersJson = parametersJson;
        this.rowCount = rowCount;
        this.requestedBy = requestedBy;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getReportType() { return reportType; }
    public String getExportFormat() { return exportFormat; }
    public String getFilename() { return filename; }
    public int getRowCount() { return rowCount; }
    public Instant getCreatedAt() { return createdAt; }
}
