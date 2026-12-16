from collections import defaultdict
from datetime import timedelta
from typing import Dict, List, Tuple

import numpy as np
from sklearn.ensemble import IsolationForest

from app.schemas import AnomalyDetectionRequest, AnomalyDetectionResponse, FlaggedAnomaly


def detect_payment_anomalies(request: AnomalyDetectionRequest) -> AnomalyDetectionResponse:
    anomalies: List[FlaggedAnomaly] = []
    flagged_keys = set()

    txns = sorted(request.transactions, key=lambda t: t.created_at)

    # 1. Statistical + IsolationForest amount outliers (when enough history exists)
    if len(txns) >= 5:
        amounts = np.array([float(t.amount) for t in txns], dtype=float)
        median = float(np.median(amounts))
        mad = float(np.median(np.abs(amounts - median))) or max(median * 0.15, 1.0)

        iso_scores: Dict[int, float] = {}
        if len(txns) >= 12:
            features = np.array(
                [[float(t.amount), float(t.created_at.hour)] for t in txns],
                dtype=float,
            )
            clf = IsolationForest(contamination=0.1, random_state=42)
            preds = clf.fit_predict(features)
            scores = clf.decision_function(features)
            for idx, pred in enumerate(preds):
                if pred == -1:
                    iso_scores[txns[idx].payment_id] = float(abs(scores[idx]))

        for t in txns:
            mod_z = 0.6745 * abs(float(t.amount) - median) / mad
            is_iso = t.payment_id in iso_scores
            if (mod_z >= 3.5 or is_iso) and float(t.amount) > median * 1.5:
                key = ("PAYMENT", t.payment_id, "UNUSUAL_AMOUNT")
                if key not in flagged_keys:
                    flagged_keys.add(key)
                    score = round(min(0.99, max(0.55, mod_z / 10.0)), 3)
                    anomalies.append(
                        FlaggedAnomaly(
                            source_type="PAYMENT",
                            source_id=t.payment_id,
                            anomaly_type="UNUSUAL_AMOUNT",
                            severity="HIGH" if mod_z >= 6.0 else "MEDIUM",
                            score=score,
                            reason=(
                                f"Amount {t.currency} {t.amount:.2f} deviates significantly from tenant median "
                                f"({t.currency} {median:.2f}, modified Z-score={mod_z:.2f}). Signal for review only."
                            ),
                            review_signal_only=True,
                        )
                    )

    # 2. Duplicate amount / rapid-repeat transaction pattern within 10 minutes
    by_customer_amount: Dict[Tuple[int, float], List] = defaultdict(list)
    by_customer_time: Dict[int, List] = defaultdict(list)

    for t in txns:
        if t.customer_id is not None:
            by_customer_amount[(t.customer_id, round(float(t.amount), 2))].append(t)
            by_customer_time[t.customer_id].append(t)

    for (cust_id, amt), group in by_customer_amount.items():
        if len(group) >= 2:
            for i in range(1, len(group)):
                delta = group[i].created_at - group[i - 1].created_at
                if delta <= timedelta(minutes=10):
                    p = group[i]
                    anomalies.append(
                        FlaggedAnomaly(
                            source_type="PAYMENT",
                            source_id=p.payment_id,
                            anomaly_type="DUPLICATE_PATTERN",
                            severity="HIGH",
                            score=0.90,
                            reason=(
                                f"Customer #{cust_id} had repeated payment of {p.currency} {amt:.2f} "
                                f"within {int(delta.total_seconds())}s of payment #{group[i - 1].payment_id}."
                            ),
                            review_signal_only=True,
                        )
                    )

    for cust_id, group in by_customer_time.items():
        # Sliding 1-hour burst check (>= 4 attempts)
        start_idx = 0
        for end_idx in range(len(group)):
            while group[end_idx].created_at - group[start_idx].created_at > timedelta(hours=1):
                start_idx += 1
            window_count = end_idx - start_idx + 1
            if window_count >= 4:
                p = group[end_idx]
                anomalies.append(
                    FlaggedAnomaly(
                        source_type="PAYMENT",
                        source_id=p.payment_id,
                        anomaly_type="HIGH_FREQUENCY_BURST",
                        severity="MEDIUM",
                        score=0.78,
                        reason=(
                            f"Customer #{cust_id} triggered {window_count} payment attempts inside a 1-hour window."
                        ),
                        review_signal_only=True,
                    )
                )
                break

    # 3. Suspicious reconciliation discrepancies
    for rec in request.reconciliation_records:
        if rec.match_status in {"AMOUNT_MISMATCH", "DUPLICATE", "UNMATCHED_EXTERNAL"}:
            diff = abs(rec.external_amount - (rec.internal_amount or 0.0))
            anomalies.append(
                FlaggedAnomaly(
                    source_type="RECONCILIATION",
                    source_id=rec.record_id,
                    anomaly_type=f"RECON_{rec.match_status}",
                    severity="HIGH" if rec.match_status == "AMOUNT_MISMATCH" and diff > 50 else "MEDIUM",
                    score=0.82 if rec.match_status == "AMOUNT_MISMATCH" else 0.72,
                    reason=(
                        f"Statement transaction {rec.external_txn_id} flagged as {rec.match_status} "
                        f"({rec.discrepancy_type or 'discrepancy'}, delta={diff:.2f})."
                    ),
                    review_signal_only=True,
                )
            )

    return AnomalyDetectionResponse(
        organization_id=request.organization_id,
        analyzed_payments=len(txns),
        analyzed_reconciliations=len(request.reconciliation_records),
        anomalies=anomalies,
    )
