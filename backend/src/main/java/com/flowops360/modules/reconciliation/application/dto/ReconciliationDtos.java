package com.flowops360.modules.reconciliation.application.dto;

import com.flowops360.modules.reconciliation.domain.ReconciliationBatch;
import com.flowops360.modules.reconciliation.domain.ReconciliationMatchStatus;
import com.flowops360.modules.reconciliation.domain.ReconciliationRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ReconciliationDtos {

    private ReconciliationDtos() {
    }

    public record StatementRowInput(
            @NotBlank @Size(max = 128) String externalTxnId,
            @Size(max = 128) String orderRef,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            LocalDate txnDate
    ) {
    }

    public record ImportStatementJsonRequest(
            @NotBlank @Size(max = 255) String sourceFilename,
            @NotEmpty @Valid List<StatementRowInput> rows
    ) {
    }

    public record ResolveRecordRequest(
            @NotBlank @Size(max = 500) String resolutionNotes
    ) {
    }

    public record ReconciliationBatchResponse(
            Long id,
            String batchReference,
            String sourceFilename,
            int totalRecords,
            int matchedCount,
            int discrepancyCount,
            String status,
            Instant createdAt
    ) {
        public static ReconciliationBatchResponse from(ReconciliationBatch b) {
            return new ReconciliationBatchResponse(
                    b.getId(),
                    b.getBatchReference(),
                    b.getSourceFilename(),
                    b.getTotalRecords(),
                    b.getMatchedCount(),
                    b.getDiscrepancyCount(),
                    b.getStatus(),
                    b.getCreatedAt()
            );
        }
    }

    public record ReconciliationRecordResponse(
            Long id,
            Long batchId,
            Long matchedPaymentId,
            String externalTxnId,
            String externalOrderRef,
            BigDecimal externalAmount,
            BigDecimal internalAmount,
            String currency,
            String externalCurrency,
            LocalDate externalTxnDate,
            ReconciliationMatchStatus matchStatus,
            String discrepancyType,
            String resolutionNotes,
            Long resolvedBy,
            Instant resolvedAt
    ) {
        public static ReconciliationRecordResponse from(ReconciliationRecord r) {
            return new ReconciliationRecordResponse(
                    r.getId(),
                    r.getBatchId(),
                    r.getMatchedPaymentId(),
                    r.getExternalTxnId(),
                    r.getExternalOrderRef(),
                    r.getExternalAmount(),
                    r.getInternalAmount(),
                    r.getCurrency(),
                    r.getExternalCurrency(),
                    r.getExternalTxnDate(),
                    r.getMatchStatus(),
                    r.getDiscrepancyType(),
                    r.getResolutionNotes(),
                    r.getResolvedBy(),
                    r.getResolvedAt()
            );
        }
    }

    public record ReconciliationReportResponse(
            ReconciliationBatchResponse batch,
            long matchedCount,
            long duplicateCount,
            long amountMismatchCount,
            long unmatchedExternalCount,
            long unmatchedInternalCount,
            long resolvedCount,
            BigDecimal totalExternalAmount,
            BigDecimal totalMatchedInternalAmount,
            List<ReconciliationRecordResponse> records
    ) {
    }
}
