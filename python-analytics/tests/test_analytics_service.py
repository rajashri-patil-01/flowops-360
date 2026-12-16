from datetime import date, datetime, timedelta, timezone
from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_endpoint():
    res = client.get("/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "UP"
    assert "pandas" in body
    assert "scikit_learn" in body


def test_demand_forecast_chronological_evaluation_and_no_leakage():
    start = date(2026, 1, 1)
    history = []
    for i in range(35):
        # Weekly cycle + mild upward trend
        qty = 10 + (i * 0.3) + (4 if i % 7 in (4, 5) else 0)
        history.append({"sale_date": (start + timedelta(days=i)).isoformat(), "quantity_sold": round(qty, 2)})

    res = client.post(
        "/internal/v1/forecasts/demand",
        json={
            "organization_id": 1,
            "product_id": 101,
            "sku": "SKU-AI-1",
            "horizon_days": 21,
            "frequency": "WEEKLY",
            "history": history,
        },
    )
    assert res.status_code == 200
    data = res.json()
    ev = data["evaluation"]
    assert ev["sufficient_data"] is True
    assert ev["train_observations"] + ev["test_observations"] == 35
    assert ev["baseline_mae"] is not None and ev["baseline_mae"] >= 0
    assert ev["selected_mae"] is not None and ev["selected_mae"] >= 0
    assert ev["model_name"] in {"RIDGE_SEASONAL_AUTOREGRESSIVE", "ROLLING_7D_MOVING_AVG"}
    assert len(data["predictions"]) == 3
    for bucket in data["predictions"]:
        assert bucket["lower_bound"] <= bucket["predicted_quantity"] <= bucket["upper_bound"]


def test_demand_forecast_insufficient_data_fallback_never_fabricates_accuracy():
    start = date(2026, 3, 1)
    history = [
        {"sale_date": (start + timedelta(days=i)).isoformat(), "quantity_sold": 5}
        for i in range(4)
    ]
    res = client.post(
        "/internal/v1/forecasts/demand",
        json={
            "organization_id": 1,
            "product_id": 102,
            "sku": "SKU-SPARSE",
            "horizon_days": 14,
            "frequency": "DAILY",
            "history": history,
        },
    )
    assert res.status_code == 200
    ev = res.json()["evaluation"]
    assert ev["sufficient_data"] is False
    assert ev["model_name"] == "SIMPLE_MOVING_AVG_FALLBACK"
    assert ev["baseline_mae"] is None
    assert ev["selected_mae"] is None
    assert ev["confidence_level"] == "LOW"


def test_inventory_intelligence_depletion_safety_stock_and_classifications():
    res = client.post(
        "/internal/v1/recommendations/inventory",
        json={
            "organization_id": 2,
            "lead_time_days": 7,
            "service_level_z": 1.65,
            "items": [
                {
                    "warehouse_id": 1,
                    "warehouse_code": "WH-EAST",
                    "product_id": 201,
                    "sku": "SKU-FAST-LOW",
                    "available_stock": 8,
                    "reserved_stock": 2,
                    "reorder_level": 10,
                    "daily_sales_last_30d": [4.0] * 30,
                },
                {
                    "warehouse_id": 1,
                    "warehouse_code": "WH-EAST",
                    "product_id": 202,
                    "sku": "SKU-SLOW",
                    "available_stock": 90,
                    "reserved_stock": 0,
                    "reorder_level": 5,
                    "daily_sales_last_30d": [0.0] * 30,
                },
                {
                    "warehouse_id": 1,
                    "warehouse_code": "WH-EAST",
                    "product_id": 203,
                    "sku": "SKU-OVERSTOCK",
                    "available_stock": 500,
                    "reserved_stock": 0,
                    "reorder_level": 10,
                    "daily_sales_last_30d": [2.0] * 30,
                },
            ],
        },
    )
    assert res.status_code == 200
    recs = {r["sku"]: r for r in res.json()["recommendations"]}

    assert recs["SKU-FAST-LOW"]["recommendation_type"] == "CRITICAL_LOW_STOCK"
    assert recs["SKU-FAST-LOW"]["recommended_reorder_qty"] > 0
    assert recs["SKU-FAST-LOW"]["estimated_days_to_depletion"] == 2.0
    assert recs["SKU-FAST-LOW"]["requires_human_approval"] is True

    assert recs["SKU-SLOW"]["recommendation_type"] == "SLOW_MOVING"
    assert recs["SKU-SLOW"]["recommended_reorder_qty"] == 0

    assert recs["SKU-OVERSTOCK"]["recommendation_type"] == "OVERSTOCK"
    assert recs["SKU-OVERSTOCK"]["recommended_reorder_qty"] == 0


def test_anomaly_detection_amount_duplicate_burst_and_reconciliation():
    base_time = datetime(2026, 4, 1, 10, 0, tzinfo=timezone.utc)
    txns = [
        {
            "payment_id": i + 1,
            "order_id": 100 + i,
            "customer_id": 10 + i,
            "amount": 100.0 + (i % 3) * 5.0,
            "currency": "USD",
            "status": "SUCCESS",
            "created_at": (base_time + timedelta(hours=i)).isoformat(),
        }
        for i in range(12)
    ]
    # Unusual amount + duplicate within 3 minutes + burst (>=4 attempts by customer 99 in 1h)
    txns.append(
        {
            "payment_id": 90,
            "order_id": 200,
            "customer_id": 99,
            "amount": 9500.0,
            "currency": "USD",
            "status": "SUCCESS",
            "created_at": (base_time + timedelta(hours=20)).isoformat(),
        }
    )
    for k in range(4):
        txns.append(
            {
                "payment_id": 91 + k,
                "order_id": 201 + k,
                "customer_id": 99,
                "amount": 250.0,
                "currency": "USD",
                "status": "FAILED",
                "created_at": (base_time + timedelta(hours=21, minutes=k * 2)).isoformat(),
            }
        )

    res = client.post(
        "/internal/v1/anomalies/detect",
        json={
            "organization_id": 3,
            "transactions": txns,
            "reconciliation_records": [
                {
                    "record_id": 501,
                    "external_txn_id": "EXT-MISMATCH-1",
                    "match_status": "AMOUNT_MISMATCH",
                    "external_amount": 180.0,
                    "internal_amount": 250.0,
                    "discrepancy_type": "AMOUNT_MISMATCH",
                }
            ],
        },
    )
    assert res.status_code == 200
    anomalies = res.json()["anomalies"]
    types = {a["anomaly_type"] for a in anomalies}
    assert "UNUSUAL_AMOUNT" in types
    assert "DUPLICATE_PATTERN" in types
    assert "HIGH_FREQUENCY_BURST" in types
    assert "RECON_AMOUNT_MISMATCH" in types
    assert all(a["review_signal_only"] is True and len(a["reason"]) > 10 for a in anomalies)


def test_service_key_enforcement(monkeypatch):
    monkeypatch.setenv("ANALYTICS_SERVICE_KEY", "super-secret-stage6-key")
    res = client.post(
        "/internal/v1/anomalies/detect",
        headers={"X-Analytics-Service-Key": "wrong-key"},
        json={"organization_id": 1, "transactions": [], "reconciliation_records": []},
    )
    assert res.status_code == 401
