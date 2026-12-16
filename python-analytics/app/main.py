import hmac
import os
from typing import Optional

import numpy as np
import pandas as pd
import sklearn
from fastapi import FastAPI, Header, HTTPException, status

from app.schemas import (
    AnomalyDetectionRequest,
    AnomalyDetectionResponse,
    DemandForecastRequest,
    DemandForecastResponse,
    InventoryIntelligenceRequest,
    InventoryIntelligenceResponse,
)
from app.services.anomaly_detector import detect_payment_anomalies
from app.services.forecasting import generate_demand_forecast
from app.services.inventory_intel import compute_inventory_recommendations

app = FastAPI(
    title="FlowOps 360 AI & Business Intelligence Service",
    version="1.0.0",
    description="Isolated tenant-scoped Pandas/NumPy/Scikit-learn analytics microservice.",
)


def _verify_service_key(provided_key: Optional[str]) -> None:
    expected = os.getenv("ANALYTICS_SERVICE_KEY", "")
    if not expected:
        return
    if not provided_key or not hmac.compare_digest(provided_key, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing analytics service key",
        )


@app.get("/health")
def health():
    return {
        "status": "UP",
        "pandas": pd.__version__,
        "numpy": np.__version__,
        "scikit_learn": sklearn.__version__,
    }


@app.post("/internal/v1/forecasts/demand", response_model=DemandForecastResponse)
def forecast_demand(
    request: DemandForecastRequest,
    x_analytics_service_key: Optional[str] = Header(default=None),
):
    _verify_service_key(x_analytics_service_key)
    return generate_demand_forecast(request)


@app.post("/internal/v1/recommendations/inventory", response_model=InventoryIntelligenceResponse)
def inventory_recommendations(
    request: InventoryIntelligenceRequest,
    x_analytics_service_key: Optional[str] = Header(default=None),
):
    _verify_service_key(x_analytics_service_key)
    return compute_inventory_recommendations(request)


@app.post("/internal/v1/anomalies/detect", response_model=AnomalyDetectionResponse)
def detect_anomalies(
    request: AnomalyDetectionRequest,
    x_analytics_service_key: Optional[str] = Header(default=None),
):
    _verify_service_key(x_analytics_service_key)
    return detect_payment_anomalies(request)
