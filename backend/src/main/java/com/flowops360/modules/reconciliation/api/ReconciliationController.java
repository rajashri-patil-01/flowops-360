package com.flowops360.modules.reconciliation.api;

import com.flowops360.modules.reconciliation.application.ReconciliationService;
import com.flowops360.modules.reconciliation.application.StatementCsvParser;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ImportStatementJsonRequest;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationBatchResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationRecordResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationReportResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ResolveRecordRequest;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.StatementRowInput;
import com.flowops360.modules.reconciliation.domain.ReconciliationMatchStatus;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reconciliation")
@Tag(name = "Reconciliation", description = "CSV statement import, matching, mismatch/duplicate detection & exception resolution")
public class ReconciliationController {

    private final ReconciliationService reconciliationService;
    private final StatementCsvParser csvParser;

    public ReconciliationController(ReconciliationService reconciliationService, StatementCsvParser csvParser) {
        this.reconciliationService = reconciliationService;
        this.csvParser = csvParser;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('RECONCILIATION:IMPORT')")
    @Operation(summary = "Upload CSV bank/payment statement and run automated reconciliation")
    public ResponseEntity<ApiResponse<ReconciliationReportResponse>> importCsv(
            @RequestParam("file") MultipartFile file) {
        List<StatementRowInput> rows = csvParser.parse(file);
        ReconciliationReportResponse report = reconciliationService.importAndReconcile(
                requireOrgId(), file.getOriginalFilename(), rows);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Statement imported and reconciled", report));
    }

    @PostMapping("/import-json")
    @PreAuthorize("hasAuthority('RECONCILIATION:IMPORT')")
    @Operation(summary = "Import structured JSON payment statement rows and reconcile")
    public ResponseEntity<ApiResponse<ReconciliationReportResponse>> importJson(
            @Valid @RequestBody ImportStatementJsonRequest request) {
        ReconciliationReportResponse report = reconciliationService.importAndReconcile(
                requireOrgId(), request.sourceFilename(), request.rows());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Statement imported and reconciled", report));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('RECONCILIATION:IMPORT') or hasAuthority('PAYMENT:READ')")
    @Operation(summary = "List reconciliation batches")
    public ApiResponse<PageResponse<ReconciliationBatchResponse>> listBatches(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(reconciliationService.listBatches(
                requireOrgId(), PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @GetMapping("/batches/{batchId}/report")
    @PreAuthorize("hasAuthority('RECONCILIATION:IMPORT') or hasAuthority('PAYMENT:READ')")
    @Operation(summary = "Get full reconciliation report for a batch")
    public ApiResponse<ReconciliationReportResponse> getBatchReport(@PathVariable Long batchId) {
        return ApiResponse.ok(reconciliationService.getBatchReport(requireOrgId(), batchId));
    }

    @GetMapping("/records")
    @PreAuthorize("hasAuthority('RECONCILIATION:IMPORT') or hasAuthority('PAYMENT:READ')")
    @Operation(summary = "Search reconciliation records & exceptions")
    public ApiResponse<PageResponse<ReconciliationRecordResponse>> searchRecords(
            @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) ReconciliationMatchStatus matchStatus,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(reconciliationService.searchRecords(
                requireOrgId(), batchId, matchStatus, search, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @PatchMapping("/records/{recordId}/resolve")
    @PreAuthorize("hasAuthority('RECONCILIATION:RESOLVE')")
    @Operation(summary = "Manually resolve a reconciliation discrepancy")
    public ApiResponse<ReconciliationRecordResponse> resolveRecord(
            @PathVariable Long recordId,
            @Valid @RequestBody ResolveRecordRequest request) {
        return ApiResponse.ok("Reconciliation exception resolved",
                reconciliationService.resolveException(requireOrgId(), recordId, request.resolutionNotes()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
