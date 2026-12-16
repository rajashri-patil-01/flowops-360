from datetime import date, datetime
from typing import List, Optional
from pydantic import BaseModel, Field


class SalesPoint(BaseModel):
    sale_date: date
    quantity_sold: float = Field(ge=0)
    revenue: float = Field(ge=0, default=0.0)


class DemandForecastRequest(BaseModel):
    organization_id: int = Field(gt=0)
    product_id: int = Field(gt=0)
    sku: str = Field(min_length=1, max_length=64)
    horizon_days: int = Field(default=30, ge=7, le=180)
    frequency: str = Field(default="WEEKLY")  # DAILY, WEEKLY, MONTHLY
    history: List[SalesPoint] = Field(default_factory=list)


class ForecastBucket(BaseModel):
    period_start: date
    period_end: date
    predicted_quantity: float
    lower_bound: float
    upper_bound: float


class ModelEvaluationReport(BaseModel):
    model_name: str
    model_version: str
    sufficient_data: bool
    train_observations: int
    test_observations: int
    baseline_name: str
    baseline_mae: Optional[float] = None
    selected_mae: Optional[float] = None
    wape: Optional[float] = None
    confidence_level: str
    notes: str


class DemandForecastResponse(BaseModel):
    organization_id: int
    product_id: int
    sku: str
    frequency: str
    horizon_days: int
    evaluation: ModelEvaluationReport
    predictions: List[ForecastBucket]


class WarehouseStockSnapshot(BaseModel):
    warehouse_id: int = Field(gt=0)
    warehouse_code: str
    product_id: int = Field(gt=0)
    sku: str
    available_stock: int = Field(ge=0)
    reserved_stock: int = Field(ge=0)
    reorder_level: int = Field(ge=0)
    daily_sales_last_30d: List[float] = Field(default_factory=list)


class InventoryIntelligenceRequest(BaseModel):
    organization_id: int = Field(gt=0)
    lead_time_days: int = Field(default=7, ge=1, le=90)
    service_level_z: float = Field(default=1.65, ge=1.0, le=3.0)
    items: List[WarehouseStockSnapshot] = Field(default_factory=list)


class InventoryRecommendationItem(BaseModel):
    warehouse_id: int
    warehouse_code: str
    product_id: int
    sku: str
    recommendation_type: str  # CRITICAL_LOW_STOCK, REORDER_RECOMMENDED, SLOW_MOVING, OVERSTOCK, HEALTHY
    avg_daily_demand: float
    estimated_days_to_depletion: Optional[float]
    estimated_depletion_date: Optional[date]
    suggested_safety_stock: int
    suggested_reorder_point: int
    recommended_reorder_qty: int
    confidence: str
    reason: str
    requires_human_approval: bool = True


class InventoryIntelligenceResponse(BaseModel):
    organization_id: int
    generated_at: datetime
    recommendations: List[InventoryRecommendationItem]


class PaymentTransactionSample(BaseModel):
    payment_id: int
    order_id: Optional[int] = None
    customer_id: Optional[int] = None
    amount: float = Field(ge=0)
    currency: str = "USD"
    status: str
    gateway_txn_id: Optional[str] = None
    created_at: datetime


class ReconciliationAnomalyInput(BaseModel):
    record_id: int
    external_txn_id: str
    match_status: str
    external_amount: float
    internal_amount: Optional[float] = None
    discrepancy_type: Optional[str] = None


class AnomalyDetectionRequest(BaseModel):
    organization_id: int = Field(gt=0)
    transactions: List[PaymentTransactionSample] = Field(default_factory=list)
    reconciliation_records: List[ReconciliationAnomalyInput] = Field(default_factory=list)


class FlaggedAnomaly(BaseModel):
    source_type: str  # PAYMENT or RECONCILIATION
    source_id: int
    anomaly_type: str
    severity: str  # LOW, MEDIUM, HIGH
    score: float
    reason: str
    review_signal_only: bool = True


class AnomalyDetectionResponse(BaseModel):
    organization_id: int
    analyzed_payments: int
    analyzed_reconciliations: int
    anomalies: List[FlaggedAnomaly]
