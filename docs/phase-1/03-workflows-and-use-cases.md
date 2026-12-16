# FlowOps 360 — Business Workflows & Use Cases

**Document Version:** 1.0 (Phase 1 Baseline)

---

## 1. End-to-End Order-to-Cash (O2C) Lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT: Create Order
    DRAFT --> PENDING_CONFIRMATION: Submit Order
    PENDING_CONFIRMATION --> CONFIRMED: Confirm & Reserve Stock (Tx Lock)
    PENDING_CONFIRMATION --> CANCELLED: Cancel Before Confirmation
    CONFIRMED --> CANCELLED: Cancel / Reservation Expired (Release Stock)
    CONFIRMED --> PROCESSING: Payment Captured -> Invoice Generated
    PROCESSING --> PACKED: Warehouse Picks & Packs Items
    PACKED --> SHIPPED: Shipment Created & Dispatched (Deduct Stock)
    SHIPPED --> DELIVERED: Carrier Delivery Confirmed
    DELIVERED --> RETURN_REQUESTED: Customer Submits Return
    RETURN_REQUESTED --> RETURNED: Approved & Inspected (Restock/Scrap)
    RETURNED --> REFUNDED: Finance Processes Refund
    CONFIRMED --> REFUNDED: Paid Order Cancelled -> Refund + Release Stock
```

---

## 2. Core Business Workflow Sequence Diagrams

### Workflow A: Concurrent Order Confirmation & Stock Reservation (Overselling Prevention)

```mermaid
sequenceDiagram
    autonumber
    actor C1 as Customer / Sales Mgr A
    actor C2 as Customer / Sales Mgr B
    participant API as OrderController
    participant SVC as OrderService
    participant INV as InventoryService
    participant DB as MySQL 8 (InnoDB)
    participant OUT as Outbox Relay / RabbitMQ

    par Simultaneous Confirmations for Same SKU (Available = 5, Requested = 4 each)
        C1->>API: POST /api/v1/orders/101/confirm
        C2->>API: POST /api/v1/orders/102/confirm
    end

    API->>SVC: confirmOrder(101) & confirmOrder(102)
    Note over SVC,DB: Both open @Transactional & sort (warehouseId, productId) ASC

    SVC->>DB: Tx1: SELECT * FROM inventory WHERE ... FOR UPDATE (Lock Acquired)
    SVC->>DB: Tx2: SELECT * FROM inventory WHERE ... FOR UPDATE (Waits on Row Lock)

    Note over INV,DB: Tx1 checks available (5 >= 4) -> reserved_qty += 4 (avail = 1)
    SVC->>DB: Tx1: INSERT stock_reservations (expires_at = +30m) + stock_movements (RESERVE)
    SVC->>DB: Tx1: UPDATE orders SET status='CONFIRMED' + INSERT outbox_events
    DB-->>SVC: Tx1 COMMIT (Lock Released)
    SVC-->>C1: 200 OK (CONFIRMED, reservation expires_at)

    Note over INV,DB: Tx2 wakes up, reads fresh committed row (available = 1 < 4)
    SVC->>DB: Tx2: Throws InsufficientStockException -> ROLLBACK
    SVC-->>C2: 409 Conflict (INSUFFICIENT_STOCK: available=1, requested=4)

    OUT->>DB: Poll outbox_events -> Publish order.confirmed to RabbitMQ
```

---

### Workflow B: Idempotent Payment Capture & Automated Invoice Generation

```mermaid
sequenceDiagram
    autonumber
    actor User as Customer / Finance Mgr
    participant API as PaymentController
    participant IDEM as IdempotencyService
    participant GW as SandboxPaymentGateway
    participant DB as MySQL 8
    participant RMQ as RabbitMQ
    participant INV_C as InvoiceConsumer

    User->>API: POST /api/v1/payments (Header: Idempotency-Key: uuid-123)
    API->>IDEM: checkOrAcquire(orgId, "uuid-123", payloadHash)
    alt Key already completed with same hash
        IDEM-->>API: Return cached PaymentResponse (200 OK)
    else Key already completed with DIFFERENT hash
        IDEM-->>API: 409 Conflict (IDEMPOTENCY_KEY_REUSED)
    else New Idempotency Key
        API->>GW: authorizeAndCapture(sandboxToken, amount, currency)
        GW-->>API: GatewayResult(SUCCESS, gatewayTxnId="SBX-99881")
        Note over API,DB: Single @Transactional block
        API->>DB: INSERT payments (status=CAPTURED, gateway_txn_id)
        API->>DB: UPDATE orders SET status='PROCESSING', payment_status='PAID'
        API->>DB: UPDATE stock_reservations SET status='COMMITTED' (remove expiry)
        API->>DB: UPDATE idempotency_records (status=COMPLETED, response_json)
        API->>DB: INSERT outbox_events (type='payment.captured')
        DB-->>API: COMMIT
        API-->>User: 201 Created (Payment Receipt)
        RMQ->>INV_C: Consume payment.captured
        INV_C->>DB: Lock invoice_sequence -> INSERT invoices + invoice_items -> Generate PDF metadata
    end
```

---

### Workflow C: Fulfillment, Return Inspection & Restocking Rules

```mermaid
sequenceDiagram
    autonumber
    actor WH as Warehouse Staff
    actor CUST as Customer
    actor FIN as Finance Manager
    participant API as Fulfillment & Returns API
    participant INV as InventoryService
    participant DB as MySQL 8

    WH->>API: POST /api/v1/shipments (orderId, trackingNumber, carrier, items)
    API->>DB: @Transactional: INSERT shipments + shipment_items
    API->>INV: deductReservedStock(orderId, items)
    INV->>DB: FOR UPDATE inventory -> on_hand -= qty, reserved -= qty
    INV->>DB: INSERT stock_movements (type='DEDUCT') + stock_reservations.status='FULFILLED'
    API->>DB: UPDATE orders SET status='SHIPPED' -> later 'DELIVERED'

    CUST->>API: POST /api/v1/returns (orderId, items, reason='DEFECTIVE' or 'WRONG_SIZE')
    API->>DB: INSERT returns (status='REQUESTED') + return_items
    WH->>API: POST /api/v1/returns/{id}/inspect (itemCondition='RESELLABLE' or 'DAMAGED')
    alt Condition == RESELLABLE
        API->>INV: restockReturnedItems() -> on_hand += qty + stock_movements('RETURN_RESTOCK')
    else Condition == DAMAGED / DEFECTIVE
        API->>DB: Log non-sellable write-off movement (no sellable on_hand increase)
    end
    FIN->>API: POST /api/v1/refunds (Idempotency-Key, paymentId, returnId, amount)
    API->>DB: Validate refundable balance -> Call Sandbox Gateway -> INSERT refunds + Outbox
```

---

### Workflow D: Payment Reconciliation Engine

```mermaid
flowchart LR
    A["Import Settlement File (CSV/JSON)"] --> B["Create Reconciliation Batch"]
    B --> C["Parse External Rows & Detect Duplicate External Txn IDs"]
    C --> D{"Match Against Internal\nPayments / Refunds"}
    D -->|Exact Txn ID & Amount| E["Status: MATCHED"]
    D -->|Txn ID Found, Amount Differs| F["Status: AMOUNT_MISMATCH"]
    D -->|External Txn Not in FlowOps| G["Status: UNMATCHED_EXTERNAL"]
    D -->|Duplicate Txn ID in Batch/History| H["Status: DUPLICATE"]
    I["Internal Settled Payments\nMissing from Statement"] --> J["Status: UNMATCHED_INTERNAL"]
    E & F & G & H & J --> K["Generate Reconciliation Summary Report & Resolution Queue"]
```

---

## 3. Formal Use Case Specifications

### UC-01: Organization & Tenant Onboarding
- **Actor:** Super Admin
- **Preconditions:** Authenticated with `ROLE_SUPER_ADMIN`.
- **Main Flow:** Submit organization details (name, tax ID, currency, timezone) and initial Organization Admin account -> System creates `organizations` record, seeds default org roles/permissions, creates admin `users` record, and emits onboarding audit event.
- **Exception Flow:** Duplicate org slug/code returns `409 Conflict`.

### UC-02: User Login, Refresh & Token Revocation
- **Actor:** Any Registered User
- **Preconditions:** Active user within an `ACTIVE` organization.
- **Main Flow:** `POST /api/v1/auth/login` validates BCrypt password -> returns JWT access token (15m) + refresh token (7d). On expiry, `/auth/refresh` validates hashed refresh token, revokes old token, and issues new pair. `/auth/logout` revokes refresh token and blacklists access token `jti` in Redis.
- **Exception Flow:** Reuse of an already-rotated refresh token revokes the entire token family for security.

### UC-03: Customer Onboarding & 360 Order History
- **Actor:** Sales Manager / Organization Admin
- **Main Flow:** Create/update customer profile -> View `GET /api/v1/customers/{id}/orders` with lifetime revenue, order count, and statuses.

### UC-04: Product & SKU Catalog Management
- **Actor:** Inventory Manager / Organization Admin
- **Main Flow:** Create categories -> Add products with unique SKU per org, unit cost, selling price, tax rate, and reorder level -> Redis catalog cache is invalidated.

### UC-05: Multi-Warehouse Stock Adjustment
- **Actor:** Inventory Manager
- **Preconditions:** Warehouse and Product belong to same `organization_id`.
- **Main Flow:** Submit adjustment delta (`+/-`) with mandatory reason (`CYCLE_COUNT`, `DAMAGE`, `FOUND_STOCK`) -> Lock inventory row -> Verify `on_hand + delta >= reserved_quantity` -> Update `on_hand_quantity` -> Insert `stock_movements` audit row -> Trigger low-stock check.
- **Exception Flow:** Adjustment reducing `on_hand` below `reserved_quantity` fails with `422 Unprocessable Entity`.

### UC-06: Inter-Warehouse Stock Transfer
- **Actor:** Inventory Manager / Warehouse Staff
- **Main Flow:** Specify source warehouse, destination warehouse, product, and quantity -> Lock both inventory rows in ascending `(warehouse_id, product_id)` order -> Deduct from source `on_hand` (`TRANSFER_OUT`), increment destination `on_hand` (`TRANSFER_IN`) atomically.

### UC-07: Create Multi-Line Order with Tax & Discount Calculation
- **Actor:** Sales Manager / Customer
- **Main Flow:** Add line items `{productId, warehouseId, quantity}`, optional promo/manual discount -> Server recalculates unit prices, line discounts, tax amounts, and `grand_total` from authoritative DB product prices (never trusting client-submitted totals) -> Saves order in `PENDING_CONFIRMATION`.

### UC-08: Confirm Order & Atomic Stock Reservation
- **Actor:** Sales Manager / Customer
- **Main Flow:** Confirm order -> Acquire pessimistic locks on target `inventory` rows -> Verify `available >= qty` -> Increment `reserved_quantity` -> Create `stock_reservations` (30-min TTL) -> Update order to `CONFIRMED` -> Emit `order.confirmed` outbox event.
- **Exception Flow:** Any single insufficient SKU rolls back all reservations in the order (`409 Conflict`).

### UC-09: Cancel Order & Release Reserved Stock
- **Actor:** Sales Manager / Organization Admin / Customer (pre-shipment only)
- **Main Flow:** Lock order (`@Version`) & associated `stock_reservations` -> Mark reservations `RELEASED`, decrement `inventory.reserved_quantity`, write `RELEASE` stock movements -> Update order to `CANCELLED`. If payment was `CAPTURED`, initiate refund eligibility flag / automatic refund workflow.
- **Exception Flow:** Cancelling `SHIPPED` or `DELIVERED` order is rejected (`422`); user must use Return workflow (UC-13).

### UC-10: Idempotent Sandbox Payment Processing
- **Actor:** Customer / Sales Manager / Finance Manager
- **Main Flow:** Submit payment with `Idempotency-Key` and sandbox payment token -> Validate order is `CONFIRMED` and reservation not expired -> Execute sandbox gateway -> Persist `payments` record -> Mark order `PROCESSING` & `PAID` -> Emit `payment.captured`.
- **Exception Flow:** Sandbox declined response records `FAILED` payment row, keeps order in `CONFIRMED` (while reservation TTL remains active) so user can retry with a new `Idempotency-Key`.

### UC-11: Automated Invoice Generation & PDF Download
- **Actor:** System (Outbox Consumer) & Finance Manager / Customer
- **Main Flow:** On `payment.captured`, acquire org `invoice_sequence` lock -> Generate sequential invoice number -> Store immutable `invoices` snapshot (subtotal, discount, tax, total, customer billing address) -> Render PDF on download via `GET /api/v1/invoices/{id}/pdf`.

### UC-12: Warehouse Packing & Shipment Dispatch
- **Actor:** Warehouse Staff
- **Main Flow:** Transition `PROCESSING` -> `PACKED` -> Create shipment with carrier & tracking number -> Atomically deduct `on_hand_quantity` and `reserved_quantity`, mark reservation `FULFILLED`, and mark order `SHIPPED` -> Update carrier status until `DELIVERED`.

### UC-13: Return Request, Approval & Inspection Restocking
- **Actor:** Customer (request), Sales/Org Admin (approve), Warehouse Staff (inspect)
- **Main Flow:** Customer requests return on `DELIVERED` order -> Manager approves -> Warehouse inspects physical items -> `RESELLABLE` quantities restock into warehouse `on_hand_quantity`; `DAMAGED` quantities are quarantined/written off.

### UC-14: Refund Processing
- **Actor:** Finance Manager
- **Main Flow:** Verify captured payment & remaining refundable balance -> Require `Idempotency-Key` -> Call sandbox gateway refund API -> Persist `refunds` row -> Emit `refund.processed` outbox event.

### UC-15: Payment Reconciliation Import & Reporting
- **Actor:** Finance Manager
- **Main Flow:** Import gateway/bank CSV/JSON settlement file -> Run matching engine -> Review `MATCHED`, `UNMATCHED_EXTERNAL`, `UNMATCHED_INTERNAL`, `AMOUNT_MISMATCH`, and `DUPLICATE` records -> Mark investigated discrepancies as `RESOLVED` with notes -> Export reconciliation summary report.

### UC-16: Business Analytics & Demand Forecasting
- **Actor:** Org Admin / Sales / Inventory / Finance Manager
- **Main Flow:** Query `/api/v1/reports/*` -> Core KPIs served from Redis-cached SQL aggregations; monthly forecasting and anomaly insights proxied/computed by Python FastAPI analytics service.
