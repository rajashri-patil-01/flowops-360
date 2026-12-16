# FlowOps 360 — Performance, Caching & Optimization Report

## 1. Database & Query Optimizations Implemented
- **Flyway Composite Indexes (`V8__security_and_performance_indexes.sql`)**:
  - `idx_orders_org_status_created` (`orders(organization_id, status, created_at)`) — accelerates tenant order filtering and BI date-range aggregation.
  - `idx_payments_org_status_created` (`payments(organization_id, status, created_at)`) — eliminates full table scans in payment reporting and BI aggregation.
  - `idx_outbox_status_next_retry` (`outbox_events(status, next_retry_at)`) — supports fast outbox relay polling without scanning `PUBLISHED` rows.
  - `idx_inv_org_prod_wh` (`inventory(organization_id, product_id, warehouse_id)`) — covers multi-warehouse tenant stock lookups and reservations.
- **SQL Aggregate Pushdown (`BiAnalyticsQueryRepository.buildDashboard`)**:
  - Replaced in-JVM iteration over full `Payment` entity lists with a single parameterized JPQL aggregate (`COUNT`, `COALESCE(SUM(CASE ... capturedAmount), 0)`, `COALESCE(SUM(CASE ... refundedAmount), 0)`), bounding memory consumption regardless of transaction volume.
- **Batch Customer Loading (`OrderService.searchOrders` + `CustomerRepository.findByOrganizationIdAndIdIn`)**:
  - Eliminated N+1 customer queries and cross-tenant exposure during paginated order listings.
- **Connection Pooling & Hibernate Batching (`application.yml`)**:
  - `FlowOpsHikariPool`: `maximum-pool-size=25`, `minimum-idle=5`, `leak-detection-threshold=10000ms`, `rewriteBatchedStatements=true`, `hibernate.jdbc.batch_size=50`.

## 2. Caching Architecture (`CacheConfig`)
- Production (`@Profile("!test")`) uses `RedisCacheManager` with typed JSON serialization (`JavaTimeModule` enabled, `disableCachingNullValues()`):
  - `subscriptionPlans`: `15m` TTL (on `SubscriptionService.listActivePlans()`).
  - `biDashboard`: `60s` TTL (placed strictly on `BiAnalyticsQueryRepository.buildDashboard(...)` so `BiAnalyticsService` still enforces subscription entitlements and expiration checks on every request).
- Test profile (`@Profile("test")`) uses `ConcurrentMapCacheManager` so unit/integration tests verify cache annotations without requiring Redis.

## 3. Frontend Production Bundle Metrics (Observed `vite build`)
Command run: `cd frontend; npm run build` (`vite v6.4.6`, `2306 modules transformed`, built in **`18.66s`**).
Route-based lazy code splitting keeps the initial bootstrap bundle small while deferring heavy charting modules (`recharts`) to lazy chunks:
- `dist/index.html`: `0.49 kB` (gzip `0.34 kB`)
- `dist/assets/index-DwHc0nm4.css`: `25.72 kB` (gzip `5.09 kB`)
- `dist/assets/index-B5GU9ILP.js` (core app shell & router): `294.50 kB` (gzip **`96.14 kB`**)
- `dist/assets/ProductsCatalogPage-xC2ZFs4b.js`: `14.20 kB` (gzip `4.00 kB`)
- `dist/assets/InventoryDashboardPage-peIm1WUa.js`: `13.51 kB` (gzip `3.52 kB`)
- `dist/assets/BiAnalyticsDashboardPage-C9s5hL_S.js` (lazy Recharts chunk): `470.68 kB` (gzip `134.87 kB`)

## 4. Load Testing Benchmark Status
- Load script prepared at [`ops/load-tests/k6-order-payment-smoke.js`](ops/load-tests/k6-order-payment-smoke.js) (10 -> 25 VUs ramp, thresholds: `p(95) < 500ms`, `http_req_failed < 1%`).
- **Benchmark Caveat:** `k6` is not installed on this local host, so live HTTP p95/throughput load numbers are not claimed here and must be measured against a running Compose/staging stack.
