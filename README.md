<div align="center">

# FlowOps 360

### Enterprise Order-to-Cash, Multi-Warehouse Inventory, Fulfillment & AI SaaS Platform

**Project Owner & Lead Architect:** **Rajashri Patil** · India Edition (`INR ₹` / `IST` & Multi-Currency)

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![React 18](https://img.shields.io/badge/React-18-20232A?style=for-the-badge&logo=react&logoColor=61DAFB)
![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3.4-0F172A?style=for-the-badge&logo=tailwindcss&logoColor=38BDF8)
![MySQL 8](https://img.shields.io/badge/MySQL-8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7.4-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3.13-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-Python%203.12-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![AWS ECS](https://img.shields.io/badge/AWS-ECS%20%7C%20RDS%20%7C%20S3-232F3E?style=for-the-badge&logo=amazonaws&logoColor=FF9900)

</div>

---

**FlowOps 360** is a commercial-grade, multi-tenant **Order-to-Cash (O2C)** and **Warehouse Fulfillment** SaaS platform engineered with **Modular Monolith** boundaries (`Java 21` + `Spring Boot 3.4`), pessimistic database concurrency locking, **Transactional Outbox + RabbitMQ** event delivery, **FinTech bank reconciliation**, an **Obsidian & Indigo React** enterprise console + customer storefront, and a **Scikit-learn FastAPI** demand-forecasting & anomaly-detection sidecar.

---

## System Architecture

```mermaid
flowchart LR
    Client["React 18 + Tailwind SPA\n(Admin, Ops, Finance & Customer Portal)"]
    Proxy["Nginx / AWS ALB + CloudFront"]
    API["Spring Boot 3.4 Modular Monolith\n(Java 21 • JWT + Tenant Isolation)"]
    MySQL[("MySQL 8 + Flyway V1–V10\nRow Locks + Outbox")]
    Redis[("Redis 7.4\nPlan & Rate-Limit Cache")]
    MQ["RabbitMQ 3.13\nEvents + Retry + DLQ"]
    ML["Python 3.12 FastAPI Sidecar\n(Scikit-learn Ridge + Z-Score)"]

    Client --> Proxy --> API
    API --> MySQL
    API --> Redis
    API --> MQ
    API -->|X-Internal-Service-Key| ML
```

---

## Concurrency-Safe Order-to-Cash Flow

```mermaid
sequenceDiagram
    autonumber
    actor Buyer as Customer / Sales Manager
    participant Order as Order Engine
    participant Inv as Inventory Engine (MySQL FOR UPDATE)
    participant Pay as Payment & Webhook Engine
    participant Outbox as Outbox -> RabbitMQ
    participant InvPDF as Invoice & Financial Ledger

    Buyer->>Order: POST /api/v1/orders (Idempotency-Key)
    Order-->>Buyer: DRAFT Order Created
    Buyer->>Order: POST /api/v1/orders/{id}/confirm
    Order->>Inv: Pessimistic Lock (available = onHand - reserved)
    Inv-->>Order: Atomic Stock Reserved (TTL Expiry Scheduled)
    Buyer->>Pay: POST /api/v1/payments (Tokenized / Sandbox)
    Pay->>Outbox: Persist PaymentSucceeded in Same Transaction
    Outbox->>InvPDF: Async Idempotent Consumer Issues GST PDF Invoice
```

---

## Enterprise Modules & Capabilities

| Domain | Implemented Capabilities |
| --- | --- |
| **Multi-Tenant SaaS & RBAC** | 7 system roles (`SUPER_ADMIN`, `ORGANIZATION_ADMIN`, `SALES_MANAGER`, `INVENTORY_MANAGER`, `WAREHOUSE_STAFF`, `FINANCE_MANAGER`, `CUSTOMER`), rotating JWT refresh tokens with revocation, brute-force account lockout, Bucket4j/Redis rate limiting, Hibernate tenant isolation, and Indian subscription tiers (`Starter ₹1,499/mo`, `Professional ₹4,999/mo`, `Enterprise ₹14,999/mo`). |
| **Customer Self-Service Portal** | Live storefront (`/portal`), warehouse stock availability, GST-aware cart checkout, 5-step order tracking (`DRAFT → DELIVERED`), sandbox online payment, OpenPDF tax invoice download, and RMA return requests. |
| **Warehouse, Inventory & Procurement** | Multi-warehouse stock ledger, `PESSIMISTIC_WRITE` oversell protection, scheduled TTL reservation expiry release, warehouse-to-warehouse transfers, adjustment approvals, supplier management, and procurement PO receiving. |
| **Order & Fulfillment State Machine** | Idempotent order creation (`Idempotency-Key`), validated transitions (`DRAFT → CONFIRMED → PROCESSING → SHIPPED → DELIVERED`), multi-warehouse picking/packing, shipment tracking lifecycle, and inspection-gated return restocking. |
| **Payments, Tax Invoicing & Reconciliation** | Provider-abstracted payments, HMAC webhook signature + duplicate event protection, full/partial refunds capped at captured amount, immutable tax invoices + credit notes, and bank CSV statement matching & discrepancy resolution. |
| **BI Analytics & Python ML Sidecar** | Date/warehouse revenue trends & valuation dashboards, CSV/PDF report exports, chronological Ridge regression demand forecasting (MAE/WAPE evaluated against naive baseline), stock depletion alerts, and modified Z-score payment anomaly flags. |

---

## Key REST API Groups (`/api/v1`)

- **Identity & SaaS:** `/auth`, `/organizations`, `/users`, `/subscriptions`, `/billing`, `/audit-logs`
- **Catalog & Inventory:** `/categories`, `/products`, `/warehouses`, `/inventory`, `/stock-movements`, `/suppliers`, `/procurement`
- **Order-to-Cash & Logistics:** `/customers`, `/orders`, `/fulfillment`, `/shipments`, `/returns`, `/notifications`
- **FinTech & Intelligence:** `/payments`, `/payment-webhooks`, `/refunds`, `/invoices`, `/reconciliation`, `/analytics`, `/forecasts`, `/recommendations`, `/reports`
- **Interactive Docs & Health:** `/swagger-ui.html` (OpenAPI 3) · `/actuator/health` & `/actuator/prometheus`

---

## Repository Structure

```text
FlowOps 360/
├── backend/                 # Java 21 + Spring Boot 3.4 modular monolith, Flyway V1–V10, JUnit 5 suite
├── frontend/                # React 18 + Tailwind CSS SaaS console, Customer Portal, Vitest suite
├── python-analytics/        # Python 3.12 + FastAPI + Scikit-learn forecasting & anomaly service
├── ops/aws/                 # CloudFormation stack (VPC/RDS/ECS/S3) & ECS task definitions
├── docs/                    # Architecture specs & domain documentation
├── .github/workflows/       # GitHub Actions CI/CD pipelines (backend, frontend, python, docker)
├── docker-compose.yml       # Local full-stack orchestration (MySQL 8, Redis, RabbitMQ, Java, React, FastAPI)
└── docker-compose.prod.yml  # Production hardened overlay
```

---

## Quick Start

### Option A: Docker Compose (Full Infrastructure)

```bash
cp .env.example .env
# Configure secrets inside .env before starting
docker compose up -d --build
```

### Option B: Local Development (Backend + Frontend + Python ML)

```powershell
# 1. Start Spring Boot backend (Java 21 + MySQL 8)
cd backend
.\mvnw.cmd spring-boot:run

# 2. Start Python FastAPI analytics sidecar
cd python-analytics
uvicorn app.main:app --host 127.0.0.1 --port 8000

# 3. Start React + Vite frontend
cd frontend
npm install ; npm run dev
```

Default local endpoints: **Frontend** `http://127.0.0.1:5173` · **API / Swagger** `http://127.0.0.1:8080/swagger-ui.html` · **Python ML** `http://127.0.0.1:8000/docs`

---

## Verified Test Coverage

| Suite | Command | Result |
| --- | --- | --- |
| **Backend (JUnit 5 + Spring Boot + Mockito)** | `cd backend && .\mvnw.cmd test` | `26` passed (`1` Docker Testcontainers test skipped locally without Docker) |
| **Frontend (Vitest + React Testing Library)** | `cd frontend && npm test` | `6` test files, `16` tests passing; production `vite build` clean |
| **Python Analytics (Pytest)** | `cd python-analytics && pytest -v` | `6/6` tests passing |

---

## Documentation & Cloud Runbooks

- [`AWS-ARCHITECTURE.md`](AWS-ARCHITECTURE.md) · [`DEPLOYMENT.md`](DEPLOYMENT.md) · [`ops/aws/cloudformation-flowops360.yml`](ops/aws/cloudformation-flowops360.yml) · [`ops/aws/ecs-task-definition.json`](ops/aws/ecs-task-definition.json)
- [`DOCKER.md`](DOCKER.md) · [`docker-compose.yml`](docker-compose.yml) · [`docker-compose.prod.yml`](docker-compose.prod.yml)
- [`SECURITY.md`](SECURITY.md) · [`TESTING.md`](TESTING.md) · [`PERFORMANCE-REPORT.md`](PERFORMANCE-REPORT.md) · [`BACKUP-RECOVERY.md`](BACKUP-RECOVERY.md) · [`CI-CD.md`](CI-CD.md)
