# FlowOps 360 — Upgraded Database Architecture & ER Design

**Document Version:** 2.0 (Enterprise SaaS Upgrade)  
**Database Engine:** MySQL 8.0+ (InnoDB, `utf8mb4_unicode_ci`, Flyway-managed)

---

## 1. Upgraded Entity-Relationship Overview

Building on the 21 core entities from Phase 1, the Enterprise SaaS Upgrade adds full **Commercial SaaS Tenancy**, **Batch/Approval/Reconciliation Inventory**, **Order Splitting/Backorders/History**, **Payment Ledger & Webhook Protection**, and **Idempotent Event Processing Logs**.

```mermaid
erDiagram
    SUBSCRIPTION_PLANS ||--o{ PLAN_FEATURES : "enables"
    SUBSCRIPTION_PLANS ||--o{ TENANT_SUBSCRIPTIONS : "subscribed_by"
    ORGANIZATIONS ||--o{ TENANT_SUBSCRIPTIONS : "holds"
    ORGANIZATIONS ||--o| TENANT_CONFIGURATIONS : "configured_by"
    ORGANIZATIONS ||--o{ BILLING_HISTORY : "billed_in"
    ORGANIZATIONS ||--o{ USAGE_METRICS : "metered_in"

    ORGANIZATIONS ||--o{ USERS : "owns"
    USERS }o--o{ ROLES : "user_roles"
    ROLES }o--o{ PERMISSIONS : "role_permissions"
    USERS ||--o{ REFRESH_TOKENS : "rotates"
    ORGANIZATIONS ||--o{ LOGIN_ATTEMPTS : "monitors"

    ORGANIZATIONS ||--o{ CUSTOMERS : "manages"
    ORGANIZATIONS ||--o{ CATEGORIES : "organizes"
    ORGANIZATIONS ||--o{ PRODUCTS : "sells"
    ORGANIZATIONS ||--o{ WAREHOUSES : "operates"

    WAREHOUSES ||--o{ INVENTORY : "holds"
    PRODUCTS ||--o{ INVENTORY : "stocked_at"
    INVENTORY ||--o{ INVENTORY_BATCHES : "tracks_lots"
    WAREHOUSES ||--o{ STOCK_ADJUSTMENTS : "requests"
    WAREHOUSES ||--o{ INVENTORY_COUNTS : "audits"
    INVENTORY_COUNTS ||--|{ INVENTORY_COUNT_ITEMS : "counts"
    INVENTORY ||--o{ STOCK_MOVEMENTS : "ledgers"
    INVENTORY ||--o{ STOCK_RESERVATIONS : "reserves"

    CUSTOMERS ||--o{ ORDERS : "places"
    ORDERS ||--|{ ORDER_ITEMS : "contains"
    ORDERS ||--o{ ORDER_STATUS_HISTORY : "tracks"
    ORDER_ITEMS ||--o{ BACKORDERS : "backorders"
    ORDERS ||--o{ STOCK_RESERVATIONS : "locks"

    ORDERS ||--o{ PAYMENTS : "pays"
    PAYMENTS ||--|{ PAYMENT_TRANSACTIONS : "ledger"
    PAYMENTS ||--o{ REFUNDS : "refunds"
    ORGANIZATIONS ||--o{ WEBHOOK_EVENTS : "receives"
    ORDERS ||--o| INVOICES : "invoices"

    ORDERS ||--o{ SHIPMENTS : "ships"
    SHIPMENTS ||--|{ SHIPMENT_ITEMS : "packs"
    ORDERS ||--o{ RETURNS : "returns"
    RETURNS ||--|{ RETURN_ITEMS : "inspects"

    RECONCILIATION_BATCHES ||--|{ RECONCILIATION_RECORDS : "reconciles"
    OUTBOX_EVENTS ||--o{ EVENT_PROCESSING_LOGS : "logs"
```

---

## 2. Complete Table Inventory (Flyway Managed)

### A. Commercial Multi-Tenant SaaS & Security Tables
1. `subscription_plans` — `code` (`TRIAL`, `STARTER`, `GROWTH`, `ENTERPRISE`), `monthly_price`, `annual_price`, `max_users`, `max_warehouses`, `max_monthly_orders`, `trial_days`, `active`
2. `plan_features` — `(plan_id, feature_code)` (`ANALYTICS_AI`, `MULTI_WAREHOUSE`, `PAYMENT_RECONCILIATION`, `WEBHOOKS`, `PDF_EXPORT`)
3. `organizations` — Tenant root (`code`, `name`, `tax_id`, `base_currency`, `status`)
4. `tenant_configurations` — Per-tenant JSON/typed settings (`reservation_ttl_minutes`, `order_expiry_minutes`, `default_tax_rate`, `allow_backorders`, `auto_split_warehouses`)
5. `tenant_subscriptions` — Active plan, `status` (`TRIALING`, `ACTIVE`, `PAST_DUE`, `EXPIRED`, `CANCELLED`), `trial_ends_at`, `current_period_start`, `current_period_end`
6. `billing_history` — Subscription invoice/charge records per tenant
7. `usage_metrics` — `(organization_id, period_ym)` tracking `active_users_count`, `warehouses_count`, `orders_count`, `api_calls_count`
8. `users`, `roles`, `permissions`, `user_roles`, `role_permissions`, `refresh_tokens`
9. `login_attempts` — Email, IP address, `success`, `failure_reason`, `attempted_at` for brute-force lockout & monitoring

### B. Catalog, Customer & Advanced Inventory Engine Tables
10. `customers` — Tenant-scoped customer accounts, credit terms, billing/shipping JSON
11. `categories` — Hierarchical categories (`parent_id`)
12. `products` — `sku`, `cost_price`, `selling_price`, `tax_rate`, `reorder_level`, `track_batches` (`BOOLEAN`), `@Version`
13. `warehouses` — `code`, `name`, `priority`, `address`, `active`
14. `inventory` — `(warehouse_id, product_id)` aggregate `on_hand_quantity`, `reserved_quantity`, `CHECK (reserved_quantity <= on_hand_quantity)`, `@Version`
15. `inventory_batches` — Lot/batch tracking (`batch_number`, `manufacture_date`, `expiry_date`, `on_hand_quantity`, `reserved_quantity`) for FEFO allocation
16. `stock_adjustments` — Maker-checker adjustment workflow (`PENDING_APPROVAL`, `APPROVED`, `REJECTED`), `requested_by`, `approved_by`, `reason`
17. `inventory_counts` & `inventory_count_items` — Physical cycle counts & variance reconciliation (`system_qty`, `counted_qty`, `variance_qty`)
18. `stock_movements` — Immutable ledger (`INBOUND`, `ADJUSTMENT`, `TRANSFER_OUT`, `TRANSFER_IN`, `RESERVE`, `RELEASE`, `DEDUCT`, `RETURN_RESTOCK`, `DAMAGE_WRITE_OFF`, `RECONCILIATION`)
19. `stock_reservations` — Expiring reservation holds (`order_id`, `order_item_id`, `warehouse_id`, `batch_id`, `quantity`, `status`, `expires_at`)

### C. Advanced Order, Fulfillment & Returns Tables
20. `orders` — `order_number`, `status` (`DRAFT`, `PENDING_CONFIRMATION`, `CONFIRMED`, `PARTIALLY_ALLOCATED`, `BACKORDERED`, `PROCESSING`, `PARTIALLY_SHIPPED`, `SHIPPED`, `DELIVERED`, `CANCELLED`, `EXPIRED`, `RETURN_REQUESTED`, `RETURNED`, `REFUNDED`), `payment_status`, `expires_at`, `idempotency_key`, `@Version`
21. `order_items` — Line item snapshots + `warehouse_id` (supports multi-warehouse split lines), `allocated_quantity`, `shipped_quantity`, `backordered_quantity`
22. `order_status_history` — Immutable status transitions (`from_status`, `to_status`, `changed_by`, `reason`, `created_at`)
23. `backorders` — Explicit backorder queue when stock is insufficient and tenant `allow_backorders = true` (`PENDING`, `ALLOCATED`, `CANCELLED`)
24. `shipments` & `shipment_items` — Supports partial fulfillment & multi-warehouse dispatch
25. `returns` & `return_items` — RMA approval & per-item inspection (`RESELLABLE`, `DAMAGED`, `DEFECTIVE`)

### D. Enterprise Payment, Webhook, Invoice & Event Tables
26. `payments` — `idempotency_key`, `gateway_provider`, `gateway_txn_id`, `authorized_amount`, `captured_amount`, `refunded_amount`, `status` (`INITIATED`, `AUTHORIZED`, `CAPTURED`, `PARTIALLY_REFUNDED`, `REFUNDED`, `FAILED`) — zero raw PAN/CVV
27. `payment_transactions` — Immutable payment state transition ledger (`AUTHORIZE`, `CAPTURE`, `VOID`, `REFUND`)
28. `refunds` — `idempotency_key`, `payment_id`, `return_id`, `amount`, `status`
29. `webhook_events` — `provider`, `external_event_id` (`UNIQUE`), `event_type`, `signature_valid`, `payload_json`, `status` (`RECEIVED`, `PROCESSED`, `FAILED`, `DUPLICATE`), `retry_count`
30. `invoices` & `invoice_sequences` — Sequential tax invoices
31. `reconciliation_batches` & `reconciliation_records` — Statement import, matching & duplicate detection
32. `idempotency_records` — Global API idempotency store (`organization_id`, `idempotency_key`, `http_method`, `request_path`, `request_hash`, `status`, `response_status`, `response_body`)
33. `audit_logs` — Compliance audit log
34. `outbox_events` — Transactional outbox (`OrderCreated`, `OrderConfirmed`, `StockReserved`, `PaymentCompleted`, `InvoiceGenerated`, `ShipmentCreated`, `OrderDelivered`, `ReturnApproved`)
35. `processed_events` & `event_processing_logs` — Consumer idempotency (`UNIQUE(consumer_group, event_id)`) & failure/retry monitoring
