# FlowOps 360 — Stage 3: Inventory & Order Management Engine Guide

## 1. Plain-English Explanation of Core Business Logic

### A. Available vs. Reserved vs. Damaged Stock
- **Total Sellable Stock (`on_hand_quantity`)**: Physical units in the warehouse that are in good, sellable condition.
- **Reserved Stock (`reserved_quantity`)**: Units temporarily locked for **CONFIRMED** orders that haven't shipped yet.
- **Available Stock (`available_stock`)**: `Total Sellable Stock - Reserved Stock`. Only Available Stock can be promised to new orders.
- **Damaged Stock (`damaged_quantity`)**: Broken or quarantined units. Moving units to Damaged reduces `on_hand_quantity` and increases `damaged_quantity`, so damaged goods can **never** be accidentally sold or reserved.

### B. How FlowOps 360 Prevents Overselling Under Concurrent Orders
Imagine 5 routers are left in Warehouse 1, and two customers click **Confirm Order** at the exact same millisecond—each ordering 4 routers.
Without protection, both threads would read `available = 5`, think `5 >= 4`, and confirm both orders (selling 8 out of 5 units = **overselling**).

FlowOps 360 prevents this in two ways:
1. **Database Row Locking (`SELECT ... FOR UPDATE`)**: When confirming an order, `InventoryService.reserveStockForOrder` locks the `(warehouse_id, product_id)` row in MySQL/InnoDB inside a single `@Transactional` boundary. Thread 2 waits until Thread 1 commits (`reserved = 4`, `available = 1`), then reads the fresh committed `available = 1`, throws `InsufficientStockException` (`409 Conflict`), and rolls back cleanly.
2. **Deadlock Prevention (Deterministic Lock Ordering)**: When an order has multiple products across warehouses—or when two transfers run in opposite directions (`WH-1 -> WH-2` and `WH-2 -> WH-1`)—FlowOps 360 always sorts lock targets by `(warehouseId ASC, productId ASC)`. Because every transaction acquires locks in the exact same order, circular waits (deadlocks) cannot happen.

### C. Order State Machine & Partial Fulfillment
- Allowed transitions: `DRAFT -> CONFIRMED -> PROCESSING -> (PARTIALLY_SHIPPED ->) SHIPPED -> DELIVERED`, plus `CANCELLED` (pre-shipment only) and `RETURNED` (post-delivery only).
- **Confirming** reserves stock (`available` decreases, `reserved` increases) and writes a `RESERVE` ledger row.
- **Cancelling** a `CONFIRMED` or `PROCESSING` order automatically releases reservations (`reserved` decreases, `available` increases) and writes a `RELEASE` ledger row.
- **Partial Fulfillment** deducts only the shipped quantity from both `on_hand` and `reserved`, leaving the rest reserved until the next shipment batch!

---

## 2. REST API Examples (`/api/v1`)

### 1. Receive Inbound Stock
`POST /api/v1/inventory/inbound`
```json
{
  "warehouseId": 1,
  "productId": 10,
  "quantity": 25,
  "reorderLevelOverride": 5,
  "reason": "PO-2026-0041 supplier delivery"
}
```

### 2. Transfer Stock Between Warehouses
`POST /api/v1/inventory/transfer`
```json
{
  "sourceWarehouseId": 1,
  "targetWarehouseId": 2,
  "productId": 10,
  "quantity": 5,
  "reason": "Regional stock rebalance"
}
```

### 3. Create Order (Idempotent)
`POST /api/v1/orders`  
Headers: `Authorization: Bearer <jwt>`, `Idempotency-Key: 9b7c42d0-1122-4a99-9c22-001122334455`
```json
{
  "customerId": 3,
  "currency": "USD",
  "orderDiscountAmount": 10.00,
  "notes": "Deliver to loading dock B",
  "items": [
    {
      "productId": 10,
      "warehouseId": 1,
      "quantity": 4,
      "discountAmount": 0.00
    }
  ]
}
```

### 4. Confirm Order (Atomic Stock Reservation)
`POST /api/v1/orders/{id}/confirm`  
- Returns `200 OK` with `status: "CONFIRMED"` and `expiresAt` if stock was reserved.
- Returns `409 Conflict` (`INSUFFICIENT_STOCK`) if any line item lacks available stock (full rollback).

### 5. Partial Fulfillment
`POST /api/v1/orders/{id}/fulfill`
```json
{
  "lines": [
    { "orderItemId": 12, "quantityToShip": 2 }
  ],
  "notes": "Shipment batch 1 via FedEx"
}
```
