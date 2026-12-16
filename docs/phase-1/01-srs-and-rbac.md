# FlowOps 360 — Software Requirements Specification (SRS) & RBAC Matrix

**Document Version:** 1.0 (Phase 1 Baseline)  
**Product:** FlowOps 360 — Enterprise Order Management, Inventory & Fulfillment System  
**Architecture Style:** Multi-Tenant Modular Monolith (Microservices-Ready)

---

## 1. Executive Summary & Product Objective

FlowOps 360 is a multi-tenant, enterprise-grade **Order-to-Cash (O2C)** platform engineered for small and medium-sized businesses (SMBs) with architectural readiness for large-scale enterprise expansion. It unifies customer management, product cataloguing, multi-warehouse inventory control, concurrency-safe stock reservation, order lifecycle management, idempotent payment processing, automated PDF invoicing, fulfillment/shipping, returns/refunds, payment reconciliation, and business analytics.

### Core Design Principles
- **Strict Tenant Isolation:** Every business entity is isolated per `organization_id` at the API, service, and database layers.
- **Financial & Inventory Integrity:** ACID database transactions, pessimistic/optimistic concurrency controls to prevent overselling, idempotency keys on financial mutations, and zero storage of raw card data.
- **Event-Driven Reliability:** Transactional Outbox pattern paired with RabbitMQ for asynchronous invoice generation, notifications, analytics synchronization, and audit trails.
- **Clean Modularity:** Strictly bounded business modules inside a Spring Boot 3.x modular monolith so any module (e.g., Payments, Fulfillment, Analytics) can be extracted into a standalone microservice later.

---

## 2. User Roles & Persona Definitions

| Role Key | Display Name | Scope | Primary Responsibilities & Dashboard |
|---|---|---|---|
| `SUPER_ADMIN` | Super Admin | Platform-wide (Cross-Tenant) | Onboards/suspends organizations, monitors platform health, manages global system settings and cross-tenant audit visibility. **Dashboard:** Platform Tenant & System Health Console. |
| `ORGANIZATION_ADMIN` | Organization Admin | Single Organization | Manages org profile, staff users, custom role assignments, warehouses, tax/discount policies, audit logs, and overall org KPIs. **Dashboard:** Executive Organization Overview. |
| `SALES_MANAGER` | Sales Manager | Single Organization | Manages customer accounts, product pricing/catalog visibility, order creation/confirmation/cancellation, discounts, and sales pipeline KPIs. **Dashboard:** Sales & Order Pipeline Dashboard. |
| `INVENTORY_MANAGER` | Inventory Manager | Single Organization | Manages products, categories, SKUs, warehouses, stock adjustments, inter-warehouse transfers, low-stock thresholds, and restocking rules. **Dashboard:** Inventory Valuation & Stock Health Dashboard. |
| `WAREHOUSE_STAFF` | Warehouse Staff | Assigned Warehouse(s) / Org | Executes pick/pack workflows, confirms stock transfers, creates shipments, updates tracking/delivery status, and inspects physical returns. **Dashboard:** Fulfillment & Pick/Pack Queue. |
| `FINANCE_MANAGER` | Finance Manager | Single Organization | Monitors payments, handles failed payment escalations, approves/processes refunds, manages invoices, imports/reconciles bank & gateway statements, and views revenue analytics. **Dashboard:** Revenue, Reconciliation & Cashflow Dashboard. |
| `CUSTOMER` | Customer | Self (Own Customer Record) | Browses active product catalog, places orders, tracks order & shipment status, makes sandbox payments, downloads PDF invoices, cancels unfulfilled orders, and submits return requests. **Dashboard:** Customer Self-Service Portal. |

---

## 3. Granular Role-Based Access Control (RBAC) Matrix

Permissions follow the `<MODULE>:<ACTION>` convention.

| Permission Code | Super Admin | Org Admin | Sales Mgr | Inventory Mgr | Warehouse Staff | Finance Mgr | Customer |
|---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| `ORG:MANAGE_ALL` | Yes | - | - | - | - | - | - |
| `ORG:READ_SELF` / `ORG:UPDATE_SELF` | Yes | Yes | - | - | - | - | - |
| `USER:MANAGE` | Yes | Yes | - | - | - | - | - |
| `ROLE:ASSIGN` | Yes | Yes | - | - | - | - | - |
| `CUSTOMER:CREATE` / `CUSTOMER:UPDATE` | - | Yes | Yes | - | - | Read | Self |
| `CUSTOMER:READ` | - | Yes | Yes | - | - | Yes | Self |
| `PRODUCT:WRITE` / `CATEGORY:WRITE` | - | Yes | Partial (Price) | Yes | - | - | - |
| `PRODUCT:READ` | - | Yes | Yes | Yes | Yes | Yes | Active Only |
| `WAREHOUSE:WRITE` | - | Yes | - | Yes | - | - | - |
| `WAREHOUSE:READ` | - | Yes | Yes | Yes | Yes | Yes | - |
| `INVENTORY:ADJUST` / `INVENTORY:TRANSFER` | - | Yes | - | Yes | Execute Transfer | - | - |
| `INVENTORY:READ` | - | Yes | Yes | Yes | Yes | Read | Availability |
| `ORDER:CREATE` | - | Yes | Yes | - | - | - | Own |
| `ORDER:CONFIRM` / `ORDER:CANCEL` | - | Yes | Yes | - | - | - | Own (Cancel pre-ship) |
| `ORDER:READ` | - | Yes | Yes | Read | Fulfillment View | Yes | Own |
| `PAYMENT:INITIATE` | - | Yes | Yes | - | - | Yes | Own |
| `PAYMENT:READ` | - | Yes | Read | - | - | Yes | Own |
| `REFUND:APPROVE` / `REFUND:PROCESS` | - | Yes | - | - | - | Yes | - |
| `INVOICE:READ` / `INVOICE:DOWNLOAD` | - | Yes | Yes | - | - | Yes | Own |
| `SHIPMENT:CREATE` / `SHIPMENT:UPDATE` | - | Yes | - | - | Yes | - | - |
| `SHIPMENT:READ` | - | Yes | Yes | Yes | Yes | Yes | Own |
| `RETURN:REQUEST` | - | Yes | Yes | - | - | - | Own |
| `RETURN:APPROVE` / `RETURN:INSPECT` | - | Yes | - | Restock Rule | Inspect | Refund | - |
| `RECONCILIATION:IMPORT` / `RECONCILIATION:RESOLVE` | - | Yes | - | - | - | Yes | - |
| `ANALYTICS:SALES` | - | Yes | Yes | - | - | Yes | - |
| `ANALYTICS:INVENTORY` | - | Yes | - | Yes | - | Yes | - |
| `ANALYTICS:FINANCE` | - | Yes | - | - | - | Yes | - |
| `AUDIT_LOG:READ` | Platform | Org | - | - | - | Financial | - |

---

## 4. Functional Requirements by Module

### Module 1: Authentication & Security (`/api/v1/auth`, `/api/v1/users`, `/api/v1/organizations`)
- **FR-1.1 Registration & Onboarding:** Support Super Admin tenant creation (`organizations` + initial `ORGANIZATION_ADMIN`) and organization-scoped user/customer registration.
- **FR-1.2 Authentication:** Email + password login with BCrypt (cost >= 12) password hashing, issuing short-lived JWT Access Tokens (15 min) and rotating opaque/hashed Refresh Tokens (7 days) stored in DB/Redis.
- **FR-1.3 Token Refresh & Revocation:** Refresh endpoint rotates refresh tokens (detecting token reuse attacks). Logout and password change revoke active refresh tokens and blacklist the current access token JTI in Redis until expiry.
- **FR-1.4 Password Reset:** Secure time-limited single-use hashed reset tokens delivered asynchronously via RabbitMQ notification consumer.
- **FR-1.5 Authorization:** Method-level (`@PreAuthorize`) and endpoint-level RBAC enforcement plus mandatory `organization_id` tenant scoping.

### Module 2: Customer Management (`/api/v1/customers`)
- **FR-2.1 CRUD & Lifecycle:** Create, update, deactivate, search, and paginate customers with unique email/customer code per organization.
- **FR-2.2 Customer Profiles:** Store billing/shipping addresses, tax IDs, credit/payment terms, and status (`ACTIVE`, `SUSPENDED`, `INACTIVE`).
- **FR-2.3 History & 360 View:** Aggregate customer order history, lifetime spend, return rate, and recent interactions.

### Module 3: Product Management (`/api/v1/products`, `/api/v1/categories`)
- **FR-3.1 Hierarchical Categories:** Manage product categories (parent/child support) per organization.
- **FR-3.2 SKU & Pricing:** Enforce unique `(organization_id, sku)` constraint; track unit cost (for inventory valuation), selling price, tax rate, reorder threshold, and active/discontinued status.
- **FR-3.3 Real-Time Availability:** Expose computed `available_quantity = on_hand_quantity - reserved_quantity` across warehouses (cached in Redis with event-driven invalidation).

### Module 4: Warehouse & Inventory Management (`/api/v1/warehouses`, `/api/v1/inventory`)
- **FR-4.1 Multi-Warehouse Support:** Manage multiple physical/virtual warehouses with code, address, capacity/status, and default fulfillment priority.
- **FR-4.2 Stock Tracking & Movements:** Maintain per-`(warehouse, product)` inventory rows. Every change writes an immutable `stock_movements` ledger record (`INBOUND`, `ADJUSTMENT`, `TRANSFER_OUT`, `TRANSFER_IN`, `RESERVE`, `RELEASE`, `DEDUCT`, `RETURN_RESTOCK`).
- **FR-4.3 Stock Adjustments & Transfers:** Support reason-coded adjustments (cycle count, damage, shrinkage) and atomic two-step/single-tx inter-warehouse transfers preventing negative stock.
- **FR-4.4 Low-Stock Alerts:** Trigger low-stock alerts via domain event / RabbitMQ whenever `available_quantity <= reorder_level`.

### Module 5: Order Management (`/api/v1/orders`)
- **FR-5.1 Multi-Line Orders:** Create draft/pending orders with multiple `order_items`, warehouse allocation strategy, item-level or order-level discounts, and calculated taxes.
- **FR-5.2 Order Lifecycle State Machine:** `DRAFT` -> `PENDING_CONFIRMATION` -> `CONFIRMED` -> `PROCESSING` -> `PACKED` -> `SHIPPED` -> `DELIVERED` (with terminal/branch states `CANCELLED`, `RETURN_REQUESTED`, `RETURNED`, `REFUNDED`).
- **FR-5.3 Validation & Cancellation:** Reject invalid state transitions; cancelling a `CONFIRMED` or `PROCESSING` order automatically releases reserved stock and triggers refund workflows if already paid.

### Module 6: Stock Reservation (Embedded with Inventory & Order Domains)
- **FR-6.1 Atomic Confirmation Reservation:** Confirming an order atomically acquires pessimistic DB locks (`SELECT ... FOR UPDATE` in deterministic `(warehouse_id, product_id)` order), verifies `available_quantity >= requested_qty`, increments `reserved_quantity`, and creates `stock_reservations` rows with an expiration timestamp (`expires_at`, e.g., +30 mins if unpaid).
- **FR-6.2 Overselling Prevention:** Simultaneous orders competing for the last units are serialized at the row lock; insufficient stock fails cleanly with `409 Conflict` (`INSUFFICIENT_STOCK`) and rolls back the entire order confirmation.
- **FR-6.3 Reservation Release & Expiration:** Scheduled sweeper job releases `ACTIVE` reservations whose `expires_at < NOW()` (moving unpaid orders to `CANCELLED`/`EXPIRED`) and restores `reserved_quantity`. Fulfillment deduction converts `reserved_quantity` -> permanent `on_hand_quantity` deduction.

### Module 7: Payment Management (`/api/v1/payments`, `/api/v1/refunds`)
- **FR-7.1 Sandbox Gateway Integration:** Abstract `PaymentGatewayClient` interface with a realistic `SandboxPaymentGateway` implementation simulating authorized, captured, declined, timeout, and webhook/callback behaviors.
- **FR-7.2 Zero Raw Card Storage:** Never accept, log, or persist PAN/CVV. Store only tokenized `gateway_reference`, masked last-4/brand metadata if supplied by sandbox token, amount, currency, and status.
- **FR-7.3 Idempotency:** Require `Idempotency-Key` header on payment capture and refund endpoints; return the original response for duplicate keys with matching payloads, and reject mismatched payloads with `422`/`409`.
- **FR-7.4 Failed Payment Handling:** Record failure reason codes, allow bounded retries while reservation is active, and emit payment events to RabbitMQ.

### Module 8: Invoice Management (`/api/v1/invoices`)
- **FR-8.1 Automated Generation:** Automatically generate an immutable invoice upon order payment capture (or confirmation for B2B net terms) via domain event / outbox consumer or transactional service.
- **FR-8.2 Sequential Numbering:** Gap-safe organization-scoped invoice numbers (e.g., `INV-2026-000042`) using a sequence table/atomic counter per organization & fiscal year.
- **FR-8.3 Tax, Discount & PDF Export:** Persist line-item subtotals, tax breakdowns, and discounts; generate downloadable branded PDF invoices dynamically (OpenPDF / Flying Saucer) with invoice history tracking.

### Module 9: Fulfillment & Shipping (`/api/v1/shipments`)
- **FR-9.1 Packing & Shipment Creation:** Warehouse staff transition paid/confirmed orders through `PROCESSING` -> `PACKED` -> `SHIPPED`, supporting full or partial `shipment_items`.
- **FR-9.2 Carrier & Tracking:** Assign carrier, service level, and tracking numbers; transition shipment status (`LABEL_CREATED`, `PICKED_UP`, `IN_TRANSIT`, `OUT_FOR_DELIVERY`, `DELIVERED`, `FAILED_DELIVERY`).
- **FR-9.3 Stock Deduction:** Shipping finalizes inventory deduction (`on_hand_quantity -= qty`, `reserved_quantity -= qty`, `stock_reservations.status = FULFILLED`) and writes `DEDUCT` stock movements.

### Module 10: Returns & Refunds (`/api/v1/returns`, `/api/v1/refunds`)
- **FR-10.1 Return Request & Approval:** Customers or Sales Managers request returns for `DELIVERED` items within return eligibility rules with structured `return_reason` codes.
- **FR-10.2 Inspection & Restocking Rules:** Warehouse staff inspect returned goods and assign condition (`RESELLABLE`, `DAMAGED`, `DEFECTIVE`). Only `RESELLABLE` items trigger `RETURN_RESTOCK` back into warehouse `on_hand_quantity`; damaged items are logged as non-sellable write-offs.
- **FR-10.3 Refund Execution:** Finance Manager approves/executes partial or full refunds against the original `payment_id` (capped at `captured_amount - already_refunded_amount`), invoking the idempotent sandbox gateway.

### Module 11: Payment Reconciliation (`/api/v1/reconciliation`)
- **FR-11.1 Statement Ingestion:** Upload/import payment gateway or bank settlement statements (CSV/JSON) containing external transaction IDs, order/payment references, amounts, fees, and settlement timestamps.
- **FR-11.2 Automated Matching Engine:** Match imported records against internal `payments` and `refunds` by `gateway_transaction_id` and `amount`/`currency`.
- **FR-11.3 Discrepancy & Duplicate Detection:** Classify each record as `MATCHED`, `UNMATCHED_EXTERNAL` (missing in FlowOps), `UNMATCHED_INTERNAL` (settled missing from statement), `AMOUNT_MISMATCH`, or `DUPLICATE` (duplicate external transaction ID in batch or prior batches), and export reconciliation summary reports.

### Module 12: Analytics & Reporting (`/api/v1/reports`)
- **FR-12.1 Core KPIs:** Total revenue, total orders, pending orders, average order value, fulfillment SLA, and return rate.
- **FR-12.2 Inventory & Warehouse Reports:** Total inventory valuation (`SUM(on_hand * cost_price)`), low-stock SKU count, stock turnover, and warehouse utilization.
- **FR-12.3 Monthly & Best-Seller Analytics:** Monthly revenue/order time series, top-selling products by revenue and units, and payment method/status breakdowns.
- **FR-12.4 Python FastAPI Service:** Offload heavy statistical aggregations, demand forecasting / reorder recommendations, and anomaly/reconciliation analytics to the Python FastAPI analytics service over secured internal REST / RabbitMQ-fed read models.

---

## 5. Non-Functional Requirements (NFR)

| Category | Requirement | Target / Implementation |
|---|---|---|
| **Security** | Authentication, Transport, Tenant Isolation, Secrets | JWT RS256/HS256 + rotating refresh tokens, BCrypt >= 12, strict `organization_id` scoping, zero hardcoded secrets (env vars), CORS & security headers, Bean Validation & SQL injection prevention via JPA parameterized queries. |
| **Consistency & Concurrency** | Zero overselling & zero double charges | `@Transactional(isolation = READ_COMMITTED)` + deterministic `SELECT ... FOR UPDATE` on inventory rows; `@Version` optimistic locking on orders/payments; `Idempotency-Key` enforcement. |
| **Performance** | API Latency & Caching | P95 < 250 ms for cached catalog/dashboard reads (Redis TTL + event invalidation); composite DB indexes for all paginated/filtered queries. |
| **Scalability & Reliability** | Async Resilience | Transactional Outbox ensures zero lost domain events; RabbitMQ dead-letter queues (DLQ) with exponential retry; stateless Spring Boot nodes ready for horizontal scaling. |
| **Observability** | Logging & Auditability | Structured JSON logs with `traceId`, `organizationId`, and `userId` in MDC; immutable `audit_logs` for all sensitive state changes. |
| **API Standards** | Versioning & Docs | URI versioning `/api/v1/...`, consistent JSON response envelope, RFC-compliant HTTP status codes, OpenAPI 3.1 / Swagger UI. |

---

## 6. REST API Design Standards (`/api/v1`)

### Module Endpoints Overview
- `/api/v1/auth` — `POST /register`, `POST /login`, `POST /refresh`, `POST /logout`, `POST /password-reset/request`, `POST /password-reset/confirm`
- `/api/v1/organizations` — Organization CRUD, settings, onboarding (Super Admin / Org Admin)
- `/api/v1/users` — User CRUD, role assignment, status toggle
- `/api/v1/customers` — Customer CRUD, `GET /{id}/orders`, `GET /{id}/history`
- `/api/v1/categories` — Category tree CRUD
- `/api/v1/products` — Product CRUD, `GET /{id}/availability`
- `/api/v1/warehouses` — Warehouse CRUD, `GET /{id}/inventory`
- `/api/v1/inventory` — Stock list, `POST /adjust`, `POST /transfer`, `GET /movements`, `GET /low-stock`
- `/api/v1/orders` — Order CRUD, `POST /{id}/confirm`, `POST /{id}/cancel`, `GET /{id}/timeline`
- `/api/v1/payments` — `POST /` (with `Idempotency-Key`), `GET /{id}`, `POST /{id}/retry`, `GET /`
- `/api/v1/refunds` — `POST /` (with `Idempotency-Key`), `GET /{id}`, `GET /`
- `/api/v1/invoices` — `GET /`, `GET /{id}`, `GET /{id}/pdf`
- `/api/v1/shipments` — `POST /`, `PATCH /{id}/status`, `GET /`, `GET /{id}`
- `/api/v1/returns` — `POST /`, `POST /{id}/approve`, `POST /{id}/reject`, `POST /{id}/inspect`, `GET /`
- `/api/v1/reconciliation` — `POST /import`, `POST /batches/{batchId}/run`, `GET /records`, `PATCH /records/{id}/resolve`, `GET /reports`
- `/api/v1/reports` — `GET /overview`, `GET /revenue-monthly`, `GET /best-sellers`, `GET /inventory-valuation`, `GET /warehouse-stock`, `GET /payments`, `GET /forecast` (FastAPI)

### Standard Response Envelope
```json
{
  "success": true,
  "message": "Order confirmed and stock reserved",
  "data": { },
  "meta": {
    "page": 0,
    "size": 20,
    "totalElements": 142,
    "totalPages": 8,
    "traceId": "7f9c2e14-8a11-4b22-910c-3e4a91b2d001"
  },
  "timestamp": "2026-12-14T15:23:30Z"
}
```

---

## 7. UI/UX Design Specification

### Visual Identity & Theme
- **Color Palette:**
  - Primary Navy: `#0F172A` (sidebar/headers), `#1E293B` (elevated surfaces/text headings)
  - Canvas & Cards: `#F8FAFC` (app background), `#FFFFFF` (cards/tables with `#E2E8F0` 1px borders)
  - Subtle Enterprise Blue: `#2563EB` (primary CTA), `#3B82F6` (active indicators/charts), `#EFF6FF` (selected row/pill tint)
  - Semantic Status Badges: Emerald (`CONFIRMED`, `PAID`, `DELIVERED`, `MATCHED`), Amber (`PENDING`, `PROCESSING`, `LOW_STOCK`, `IN_TRANSIT`), Rose (`FAILED`, `CANCELLED`, `UNMATCHED`, `OUT_OF_STOCK`), Slate (`DRAFT`, `ARCHIVED`).
- **Typography:** `Inter` for UI & tables (tabular numerals `tabular-nums` for prices, SKUs, and quantities); `JetBrains Mono` for order numbers, tracking IDs, and SKU codes.
- **Layout Architecture:** Fixed collapsible left sidebar (role-filtered navigation), sticky top bar (global search, warehouse/org indicator, notification bell, user profile menu), responsive 12-column grid, standardized paginated data tables with multi-facet filters, and slide-over detail drawers.
- **Dedicated Role Dashboards:**
  1. **Org Admin / Super Admin Dashboard:** Organization KPIs, user/warehouse health, system alerts, audit feed.
  2. **Sales Manager Dashboard:** Revenue trend chart, order conversion funnel, pending confirmations, top customers/products.
  3. **Inventory Manager Dashboard:** Stock valuation KPI, low-stock alert queue, warehouse capacity & movement velocity charts.
  4. **Warehouse Staff Dashboard:** Priority pick/pack queue, pending transfers, outbound shipment tracker, incoming return inspections.
  5. **Finance Manager Dashboard:** Collected vs pending revenue, failed payment alerts, reconciliation mismatch summary, refund queue.
  6. **Customer Portal:** Clean storefront catalog, cart/checkout, order tracker timeline, invoice PDF downloads, return submission.
