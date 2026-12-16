package com.flowops360.modules.reconciliation.application;

import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.modules.payment.infrastructure.PaymentRepository;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationBatchResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationRecordResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.ReconciliationReportResponse;
import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.StatementRowInput;
import com.flowops360.modules.reconciliation.domain.ReconciliationBatch;
import com.flowops360.modules.reconciliation.domain.ReconciliationMatchStatus;
import com.flowops360.modules.reconciliation.domain.ReconciliationRecord;
import com.flowops360.modules.reconciliation.infrastructure.ReconciliationBatchRepository;
import com.flowops360.modules.reconciliation.infrastructure.ReconciliationRecordRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ReconciliationService {

    private final ReconciliationBatchRepository batchRepository;
    private final ReconciliationRecordRepository recordRepository;
    private final PaymentRepository paymentRepository;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final SubscriptionService subscriptionService;

    public ReconciliationService(
            ReconciliationBatchRepository batchRepository,
            ReconciliationRecordRepository recordRepository,
            PaymentRepository paymentRepository,
            AuditService auditService,
            OutboxService outboxService,
            SubscriptionService subscriptionService
    ) {
        this.batchRepository = batchRepository;
        this.recordRepository = recordRepository;
        this.paymentRepository = paymentRepository;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.subscriptionService = subscriptionService;
    }

    @Transactional
    public ReconciliationReportResponse importAndReconcile(
            Long orgId, String sourceFilename, List<StatementRowInput> rows) {
        subscriptionService.requireFeature(orgId, "PAYMENT_RECONCILIATION");
        Long actorId = TenantContext.getUserId() != null ? TenantContext.getUserId() : 0L;
        String batchRef = "REC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        ReconciliationBatch batch = batchRepository.saveAndFlush(
                new ReconciliationBatch(orgId, batchRef, sourceFilename, actorId));

        Set<String> seenInBatch = new HashSet<>();
        Set<Long> matchedPaymentIds = new HashSet<>();
        List<ReconciliationRecord> createdRecords = new ArrayList<>();

        int matched = 0;
        int discrepancies = 0;

        for (StatementRowInput row : rows) {
            String extTxnId = row.externalTxnId().trim();
            boolean duplicateInBatch = !seenInBatch.add(extTxnId);
            boolean duplicateInHistory = recordRepository.existsByOrganizationIdAndExternalTxnIdAndMatchStatusIn(
                    orgId, extTxnId, List.of(ReconciliationMatchStatus.MATCHED, ReconciliationMatchStatus.RESOLVED));

            if (duplicateInBatch || duplicateInHistory) {
                discrepancies++;
                createdRecords.add(recordRepository.save(new ReconciliationRecord(
                        orgId, batch.getId(), null, extTxnId, row.orderRef(),
                        row.amount(), null, row.currency(), row.currency(),
                        row.txnDate(), ReconciliationMatchStatus.DUPLICATE,
                        duplicateInBatch ? "DUPLICATE_IN_STATEMENT" : "ALREADY_RECONCILED_IN_PRIOR_BATCH")));
                continue;
            }

            Optional<Payment> paymentOpt = paymentRepository.findByOrganizationIdAndGatewayTxnId(orgId, extTxnId);
            if (paymentOpt.isEmpty()) {
                discrepancies++;
                createdRecords.add(recordRepository.save(new ReconciliationRecord(
                        orgId, batch.getId(), null, extTxnId, row.orderRef(),
                        row.amount(), null, row.currency(), row.currency(),
                        row.txnDate(), ReconciliationMatchStatus.UNMATCHED_EXTERNAL, "MISSING_INTERNAL_PAYMENT")));
                continue;
            }

            Payment payment = paymentOpt.get();
            matchedPaymentIds.add(payment.getId());
            boolean amountMatches = payment.getCapturedAmount().compareTo(row.amount()) == 0;
            boolean currencyMatches = payment.getCurrency().equalsIgnoreCase(row.currency());

            if (amountMatches && currencyMatches) {
                matched++;
                createdRecords.add(recordRepository.save(new ReconciliationRecord(
                        orgId, batch.getId(), payment.getId(), extTxnId, row.orderRef(),
                        row.amount(), payment.getCapturedAmount(), payment.getCurrency(), row.currency(),
                        row.txnDate(), ReconciliationMatchStatus.MATCHED, null)));
            } else {
                discrepancies++;
                createdRecords.add(recordRepository.save(new ReconciliationRecord(
                        orgId, batch.getId(), payment.getId(), extTxnId, row.orderRef(),
                        row.amount(), payment.getCapturedAmount(), payment.getCurrency(), row.currency(),
                        row.txnDate(), ReconciliationMatchStatus.AMOUNT_MISMATCH,
                        !currencyMatches ? "CURRENCY_MISMATCH" : "AMOUNT_MISMATCH")));
            }
        }

        // Identify settled internal payments missing from the imported statement
        List<Payment> settledPayments = paymentRepository.findByOrganizationIdAndStatusIn(
                orgId, List.of(PaymentStatus.SUCCESS, PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED));
        for (Payment p : settledPayments) {
            if (!matchedPaymentIds.contains(p.getId())) {
                discrepancies++;
                createdRecords.add(recordRepository.save(new ReconciliationRecord(
                        orgId, batch.getId(), p.getId(),
                        p.getGatewayTxnId() != null ? p.getGatewayTxnId() : "INTERNAL-" + p.getId(),
                        "ORDER-" + p.getOrderId(),
                        BigDecimal.ZERO, p.getCapturedAmount(), p.getCurrency(), p.getCurrency(),
                        LocalDate.now(), ReconciliationMatchStatus.UNMATCHED_INTERNAL, "MISSING_FROM_STATEMENT")));
            }
        }

        batch.updateSummary(createdRecords.size(), matched, discrepancies);
        ReconciliationBatch savedBatch = batchRepository.save(batch);

        auditService.record("RECONCILIATION_COMPLETED", "RECONCILIATION_BATCH", savedBatch.getId(), null,
                Map.of("batchReference", savedBatch.getBatchReference(), "matched", matched,
                        "discrepancies", discrepancies));
        outboxService.publish(orgId, "RECONCILIATION", savedBatch.getId(), "ReconciliationCompleted",
                "reconciliation.completed", Map.of("batchId", savedBatch.getId(),
                        "batchReference", savedBatch.getBatchReference(),
                        "matched", matched, "discrepancies", discrepancies));

        return buildReport(savedBatch, createdRecords);
    }

    @Transactional
    public ReconciliationRecordResponse resolveException(Long orgId, Long recordId, String resolutionNotes) {
        ReconciliationRecord record = recordRepository.findByIdAndOrganizationId(recordId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("ReconciliationRecord", recordId));
        if (record.getMatchStatus() == ReconciliationMatchStatus.MATCHED
                || record.getMatchStatus() == ReconciliationMatchStatus.RESOLVED) {
            throw new BusinessException("Reconciliation record does not require exception resolution");
        }

        record.resolve(TenantContext.getUserId(), resolutionNotes.trim());
        ReconciliationRecord saved = recordRepository.save(record);

        batchRepository.findByIdAndOrganizationId(record.getBatchId(), orgId).ifPresent(batch -> {
            batch.decrementDiscrepancy();
            batchRepository.save(batch);
        });

        auditService.record("RECONCILIATION_EXCEPTION_RESOLVED", "RECONCILIATION_RECORD", saved.getId(), null,
                Map.of("externalTxnId", saved.getExternalTxnId(), "notes", saved.getResolutionNotes()));
        return ReconciliationRecordResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ReconciliationReportResponse getBatchReport(Long orgId, Long batchId) {
        ReconciliationBatch batch = batchRepository.findByIdAndOrganizationId(batchId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("ReconciliationBatch", batchId));
        List<ReconciliationRecord> records = recordRepository
                .findByOrganizationIdAndBatchIdOrderByIdAsc(orgId, batchId);
        return buildReport(batch, records);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReconciliationBatchResponse> listBatches(Long orgId, Pageable pageable) {
        return PageResponse.from(batchRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId, pageable)
                .map(ReconciliationBatchResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReconciliationRecordResponse> searchRecords(
            Long orgId, Long batchId, ReconciliationMatchStatus matchStatus, String search, Pageable pageable) {
        String normalized = (search != null && !search.isBlank()) ? search.trim() : null;
        return PageResponse.from(recordRepository.search(orgId, batchId, matchStatus, normalized, pageable)
                .map(ReconciliationRecordResponse::from));
    }

    private ReconciliationReportResponse buildReport(ReconciliationBatch batch, List<ReconciliationRecord> records) {
        long matched = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.MATCHED).count();
        long dup = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.DUPLICATE).count();
        long mismatch = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.AMOUNT_MISMATCH).count();
        long unmExt = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.UNMATCHED_EXTERNAL).count();
        long unmInt = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.UNMATCHED_INTERNAL).count();
        long resolved = records.stream().filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.RESOLVED).count();

        BigDecimal totalExternal = records.stream()
                .map(ReconciliationRecord::getExternalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalMatchedInternal = records.stream()
                .filter(r -> r.getMatchStatus() == ReconciliationMatchStatus.MATCHED && r.getInternalAmount() != null)
                .map(ReconciliationRecord::getInternalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ReconciliationReportResponse(
                ReconciliationBatchResponse.from(batch),
                matched, dup, mismatch, unmExt, unmInt, resolved,
                totalExternal, totalMatchedInternal,
                records.stream().map(ReconciliationRecordResponse::from).toList()
        );
    }
}
