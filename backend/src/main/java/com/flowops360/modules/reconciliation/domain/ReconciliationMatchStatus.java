package com.flowops360.modules.reconciliation.domain;

public enum ReconciliationMatchStatus {
    MATCHED,
    UNMATCHED_EXTERNAL,
    UNMATCHED_INTERNAL,
    AMOUNT_MISMATCH,
    DUPLICATE,
    RESOLVED
}
