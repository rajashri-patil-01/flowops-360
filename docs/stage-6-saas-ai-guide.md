# FlowOps 360 – Stage 6: Multi-Tenant SaaS, AI Analytics & Business Intelligence Guide

## 1. Plain-Language Architecture Summary

### A. Multi-Tenant SaaS & Subscription Enforcement
- **Onboarding & Trial:** `POST /api/v1/auth/register-organization` automatically provisions a 14-day `TRIAL` subscription alongside `Organization` and `TenantConfiguration`.
- **Plan Tiers & Entitlements (`subscription_plans` + `plan_features`):**
  - `STARTER`: Basic inventory & orders, max 15 users / 2 warehouses / 2,000 monthly orders.
  - `PROFESSIONAL` (and legacy `GROWTH`): Multi-warehouse, reconciliation, BI analytics & CSV/PDF report exports (up to 50 users / 10 warehouses / 25,000 monthly orders).
  - `ENTERPRISE` (and `TRIAL`): Full access including Python `ANALYTICS_AI` (demand forecasting, inventory intelligence, anomaly detection) and higher limits (500 users / 100 warehouses / 500,000 monthly orders).
- **Guardrails & Expiration:**
  - `SubscriptionService` tracks `usage_metrics` (`active_users`, `warehouses`, `orders_count`, `ai_calls_count`) and blocks over-quota creates (`403 SUBSCRIPTION_LIMIT_EXCEEDED`), unentitled features (`403 FEATURE_NOT_ENABLED`), or expired/cancelled subscriptions (`402 SUBSCRIPTION_EXPIRED`).
  - `BillingProviderPort` + `SandboxBillingProviderAdapter` record subscription invoice charges in `billing_history` without live payment processing.
  - Platform Super Admins (`ORG:MANAGE_ALL`) can view tenant health metrics at `GET /api/v1/organizations/platform` without exposing tenant business data.

### B. Python FastAPI AI & Intelligence Service (`python-analytics/`)
Runs independently (`uvicorn app.main:app --port 8000`) with shared header authentication (`X-Analytics-Service-Key`):
1. **Demand Forecasting (`POST /internal/v1/forecasts/demand`):**
   - Builds a continuous daily Pandas series, zero-fills gaps, and splits strictly chronologically (`80/20`, zero leakage).
   - Evaluates **Scikit-learn Ridge seasonal/autoregressive regression** against a **7-day Rolling Moving Average baseline** using MAE and WAPE, picking whichever performs best on the holdout window.
   - Falls back to a conservative mean heuristic when `< 14` observations exist (`sufficient_data=false`, `baseline_mae=null`), never fabricating accuracy metrics.
2. **Inventory Intelligence (`POST /internal/v1/recommendations/inventory`):**
   - Calculates average daily burn rate, safety stock ($z \cdot \sigma \cdot \sqrt{L}$), reorder points, depletion dates, slow-moving SKUs, and overstock alerts.
   - Outputs advisory recommendations (`requires_human_approval=true`) — never auto-creates purchase orders.
3. **Payment Anomaly Detection (`POST /internal/v1/anomalies/detect`):**
   - Combines `IsolationForest` / modified Z-score amount outliers, duplicate transaction windows (`<= 10m`), 1-hour attempt bursts (`>= 4`), and reconciliation discrepancies into explainable `PENDING_REVIEW` signals.

### C. Java BI Analytics & Report Exports
- `BiAnalyticsQueryRepository` computes organization-scoped Revenue, Net Sales, Pending/Completed Orders, Inventory Valuation, Low-Stock counts, Payment Success Rate, Refunds, Top SKUs, Warehouse performance, and Monthly Revenue Trends.
- `ReportExportService` generates authorized CSV and OpenPDF reports (`SALES`, `REVENUE`, `INVENTORY`, `WAREHOUSE`, `PAYMENTS`, `REFUNDS`, `PRODUCT_PERFORMANCE`, `FORECAST`) with export history logged in `report_exports`.
