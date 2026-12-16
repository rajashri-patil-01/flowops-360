# FlowOps 360 — Enterprise SaaS System Architecture (Upgraded Baseline)

**Document Version:** 2.0 (Enterprise SaaS Upgrade)

---

## 1. High-Level System Architecture

FlowOps 360 is a **multi-tenant, DDD-aligned Modular Monolith** in Java 21 / Spring Boot 3.x paired with a React SPA frontend, MySQL 8 transactional datastore (Flyway-managed), Redis 7 cache/rate-limit/token-revocation store, RabbitMQ event broker (Transactional Outbox + DLQ + idempotent consumers), Prometheus/Grafana observability, and an independent Python FastAPI intelligence service.

```mermaid
flowchart TB
    subgraph ClientLayer["Client Tier"]
        UI["React 18 + Tailwind CSS SaaS SPA\n(Role-Specific Dashboards, Bulk Ops, Global Search)"]
    end

    subgraph EdgeLayer["Edge & Security"]
        GW["Nginx Reverse Proxy\n(TLS/HTTPS, Security Headers, Static Assets)"]
    end

    subgraph CoreBackend["FlowOps 360 Modular Monolith (Spring Boot 3.x / Java 21)"]
        direction TB
        FILTERS["CorrelationIdFilter -> RateLimitFilter -> JwtAuthFilter -> TenantContext"]
        subgraph BoundedContexts["DDD Bounded Contexts (Modules)"]
            BC_IAM["Identity & Access\n(auth, users, roles, permissions, login_attempts)"]
            BC_SAAS["SaaS & Tenant\n(organizations, plans, subscriptions, usage, billing)"]
            BC_CAT["Customer & Catalog\n(customers, categories, products)"]
            BC_INV["Inventory Engine\n(warehouses, inventory, batches, adjustments, counts, reservations, ledger)"]
            BC_ORD["Order Engine\n(orders, items, splitting, backorders, status_history, expiration)"]
            BC_PAY["Payment & Billing\n(gateway abstraction, authorize/capture, webhooks, refunds, invoices, reconciliation)"]
            BC_FUL["Fulfillment & Returns\n(shipments, partial delivery, returns, restocking)"]
            BC_BI["Analytics & Monitoring\n(SQL BI, CSV/PDF export, outbox/event monitor)"]
        end
        OUTBOX["Outbox Relay\n(FOR UPDATE SKIP LOCKED)"]
        ACT["Spring Boot Actuator\n(/actuator/health, /actuator/prometheus)"]
    end

    subgraph DataInfra["Data, Cache & Messaging"]
        MYSQL[("MySQL 8 (InnoDB + Flyway)\nTenant-Isolated + Composite Indexes")]
        REDIS[("Redis 7\nCache + Rate Limit + JWT Blacklist")]
        RMQ["RabbitMQ\nflowops.events + Retries + DLQ"]
    end

    subgraph Intelligence["Async Workers & Python FastAPI"]
        WORKERS["Idempotent Consumers\n(processed_events + event_processing_logs)"]
        FASTAPI["Python FastAPI Intelligence\n(Pandas + Scikit-learn Forecasting & Anomaly Detection)"]
        PROM["Prometheus & Grafana"]
    end

    UI -->|HTTPS /api/v1| GW
    GW --> FILTERS
    FILTERS --> BoundedContexts
    BoundedContexts --> MYSQL
    BoundedContexts <--> REDIS
    OUTBOX -->|Reads PENDING| MYSQL
    OUTBOX -->|Publishes| RMQ
    RMQ --> WORKERS
    RMQ --> FASTAPI
    BC_BI <-->|Internal Service Auth + Correlation ID| FASTAPI
    ACT --> PROM
```

---

## 2. DDD Bounded Contexts & Package Architecture

Every module follows **Clean Architecture + Dependency Inversion** inside a strict modular monolith:

```text
com.flowops360/
├── shared/
│   ├── domain/           # BaseEntity, BaseTenantEntity, DomainEvent, Money, ValueObjects
│   ├── application/      # ApiResponse, PageResponse, CorrelationIdHolder, TenantContext
│   ├── infrastructure/   # Config (Security, JPA, Redis, RabbitMQ, OpenAPI, Actuator), Filters, Outbox, Audit
│   └── exception/        # GlobalExceptionHandler, BusinessException hierarchy, ErrorCode enum
└── modules/
    ├── identity/         # Auth, JWT, RefreshToken rotation, RBAC, LoginAttempt monitoring
    ├── tenant/           # Organizations, SubscriptionPlans, TenantSubscriptions, FeatureGate, UsageTracker
    ├── customer/         # Customer profiles, history, addresses
    ├── catalog/          # Categories, Products, SKU & cost/price management
    ├── inventory/        # Warehouses, Inventory, Batches, Adjustments (approval), Transfers, Counts, Reservations, Ledger
    ├── order/            # Orders, OrderItems, Splitting, Backorders, OrderStatusHistory, Expiry Sweeper
    ├── payment/          # PaymentGateway port + SandboxAdapter, Authorize/Capture, Refunds, Webhooks, Reconciliation
    ├── invoice/          # Sequential Invoices, Tax/Discount, PDF generation
    ├── fulfillment/      # Shipments (partial/multi-warehouse), Carrier tracking
    ├── returns/          # RMA requests, Approvals, Warehouse inspection & restocking rules
    └── analytics/        # BI SQL queries, CSV/PDF reports, FastAPI Intelligence client
```

### Dependency Rules
1. Domain entities and business rules never depend on Spring Web (`HttpServletRequest`) or external HTTP clients—external integrations (Payment Gateway, FastAPI, Storage) sit behind domain **port interfaces** (`PaymentGatewayPort`, `IntelligenceClientPort`).
2. Cross-module interaction occurs exclusively via **application service facades** or **domain events** (`outbox_events`), never by injecting another module's `@Repository`.

---

## 3. Core Enterprise Patterns

### A. Multi-Tenant SaaS Isolation & Plan Enforcement
- `TenantContext` holds `organizationId` extracted strictly from the verified JWT (or system admin header override for `SUPER_ADMIN` only).
- **Subscription & Feature Gate (`FeatureGateService` / `@RequiresFeature`):** Checks active `tenant_subscriptions` (including `TRIAL` expiration), `plan_features`, and `usage_metrics` (`MAX_USERS`, `MAX_WAREHOUSES`, `MAX_MONTHLY_ORDERS`) before provisioning resources.
- **Hibernate `@Filter("tenantFilter")` + Explicit `organizationId` Queries:** Defense-in-depth ensuring zero cross-tenant data leakage (IDOR protection).

### B. Concurrency, Locking & Idempotency
- **Inventory Anti-Overselling:** Deterministic ascending lock ordering `(warehouse_id, product_id)` with `SELECT ... FOR UPDATE` inside `@Transactional(isolation = READ_COMMITTED)`. Supports batch allocation (FEFO — First Expired, First Out) and partial/split-warehouse allocation.
- **Optimistic Locking (`@Version`):** Guards orders, inventory, payments, adjustments, and subscriptions.
- **Idempotency (`idempotency_records`):** Enforced via `Idempotency-Key` header on order creation, payment authorization/capture, and refunds.

### C. Event-Driven Reliability (Transactional Outbox + RabbitMQ)
Core Domain Events published atomically via `outbox_events`:
- `OrderCreated`, `OrderConfirmed`, `StockReserved`, `PaymentCompleted`, `InvoiceGenerated`, `ShipmentCreated`, `OrderDelivered`, `ReturnApproved`
- Consumers record processed event IDs in `processed_events` and execution metadata in `event_processing_logs`, with automatic retries and Dead Letter Queues (`flowops.dlq`) plus an admin monitoring API.

### D. Security & Observability
- **Security Filters:** `CorrelationIdFilter` -> `RateLimitFilter` (Redis sliding/token bucket) -> `JwtAuthenticationFilter` (with JTI blacklist check) -> `TenantSubscriptionFilter`.
- **Login Protection:** `login_attempts` tracks failed attempts by email + IP; locks account temporarily after threshold (e.g., 5 failures in 15 min).
- **Webhooks:** HMAC-SHA256 signature verification (`X-FlowOps-Signature` + timestamp tolerance) + `webhook_events` deduplication by `(provider, external_event_id)`.
- **Observability:** Structured JSON logs (`correlationId`, `organizationId`, `userId`), Spring Boot Actuator health indicators (MySQL, Redis, RabbitMQ), and Micrometer Prometheus metrics (`/actuator/prometheus`).
