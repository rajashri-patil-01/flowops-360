package com.flowops360.modules.analytics.api;

import com.flowops360.modules.analytics.application.ReportExportService;
import com.flowops360.modules.analytics.application.ReportExportService.GeneratedReportFile;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ReportExportResponse;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports & Exports", description = "Authorized CSV & PDF business intelligence exports")
public class ReportController {

    private final ReportExportService reportExportService;

    public ReportController(ReportExportService reportExportService) {
        this.reportExportService = reportExportService;
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('REPORT:EXPORT')")
    @Operation(summary = "Export Sales, Inventory, Revenue, Payments, Refunds, Warehouse, Product, or Forecast report")
    public ResponseEntity<byte[]> export(
            @RequestParam String reportType,
            @RequestParam(defaultValue = "CSV") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long warehouseId) {
        GeneratedReportFile file = reportExportService.exportReport(
                requireOrgId(), reportType, format, startDate, endDate, warehouseId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.filename()).build());
        return ResponseEntity.ok().headers(headers).body(file.bytes());
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('REPORT:EXPORT') or hasAuthority('ANALYTICS:READ')")
    @Operation(summary = "List tenant report export audit history")
    public ApiResponse<PageResponse<ReportExportResponse>> history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(reportExportService.listExportHistory(
                requireOrgId(), PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
