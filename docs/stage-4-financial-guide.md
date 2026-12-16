# FlowOps 360 – Stage 4: Enterprise Payment, Invoice & Financial Reconciliation Guide

## 1. Plain-Language Explanation of Financial Business Logic

### A. Payment Engine & Idempotency
1. **Only Confirmed Orders Can Be Paid:** Before accepting a charge, `PaymentService` locks the order row (`CONFIRMED`) and verifies it is not already paid.
2. **Idempotency Keys Prevent Double Charges:** Every `POST /api/v1/payments` and `POST /api/v1/refunds` call requires an `Idempotency-Key` header. If the client retries due to a network drop with the exact same payload, the backend replays the original response without hitting the gateway again. Reusing the same key with a different payload returns `409 IDEMPOTENCY_CONFLICT`.
3. **Never Store Raw Card Numbers (PAN/CVV):** DTO Bean Validation (`@Pattern(regexp = "^(?!\\d{13,19}$).*$")`) rejects raw card numbers immediately with `400 Bad Request`. Only masked suffixes (`****4242`) and gateway tokens are persisted.
4. **Settlement & Inventory Commit:** When a payment succeeds (immediately or via async webhook), the system executes inside one database transaction:
   - Marks `Payment` as `SUCCESS` and transitions `Order` from `CONFIRMED` → `PROCESSING` (`paymentStatus = PAID`).
   - Commits active `StockReservation` rows.
   - Calls `InvoiceService.generateForPaidOrder(...)` to create an immutable invoice.
   - Emits `PaymentSucceeded` and `InvoiceGenerated` to `outbox_events`.

### B. Backend-Verified Webhooks & Duplicate Protection
- **Never Trust Frontend Payment Status:** External gateway callbacks arrive at `POST /api/v1/payment-webhooks/{provider}` with header `X-Webhook-Signature: sha256=<hex>`.
- `SandboxPaymentGatewayAdapter` verifies constant-time HMAC-SHA256 signatures against `flowops.payment.webhook-secret`. Invalid signatures return `401 Unauthorized` and log an `INVALID_SIGNATURE` row without altering payment state.
- Valid events are deduplicated via `(provider, external_event_id)` unique constraint in `payment_webhooks`, safely returning `duplicate=true` on repeated deliveries.

### C. Partial/Full Refunds & Approval Workflow
- Refunds can be auto-approved (immediate gateway refund) or queued as `PENDING_APPROVAL` for a Finance Manager (`approve` / `reject`).
- Concurrent refunds are serialized with a pessimistic lock on the parent `Payment` row (`findByIdAndOrganizationIdForUpdate`). Sum of active + completed refunds can never exceed `capturedAmount`; over-refunds fail with `422 BUSINESS_RULE_VIOLATION`.
- Completed refunds automatically emit a formal `CreditNote` tied to the order's invoice and transition payment status to `PARTIALLY_REFUNDED` or `REFUNDED`.

### D. Immutable Invoicing & Credit Notes
- Each organization receives sequential invoice numbers (`INV-YYYY-000001`, etc.) generated via locked rows in `invoice_sequences`, plus a frozen JSON billing snapshot (`billingSnapshot`).
- Calling `generateForPaidOrder` repeatedly for the same order returns the existing invoice idempotently (`uk_invoices_order`).
- Finalized invoices cannot be edited or deleted; corrections or cancellations generate a formal `CreditNote` (`POST /api/v1/invoices/{id}/cancel`) and PDF rendering via OpenPDF (`GET /api/v1/invoices/{id}/pdf`).

### E. CSV Financial Reconciliation
- Finance staff upload bank/gateway CSV statements (`external_txn_id,order_ref,amount,currency,txn_date`) to `POST /api/v1/reconciliation/import`.
- `StatementCsvParser` checks `.csv` extension, 5 MB limit, positive amounts, and formula-injection sanitization.
- The reconciliation engine compares statement rows against settled `Payment` rows for the tenant and classifies:
  - `MATCHED`: Transaction ID, currency, and captured amount match.
  - `DUPLICATE`: Duplicate `externalTxnId` inside the same batch or previously reconciled.
  - `AMOUNT_MISMATCH`: Transaction exists internally, but external amount or currency differs.
  - `UNMATCHED_EXTERNAL`: Present on bank statement, missing internally.
  - `UNMATCHED_INTERNAL`: Settled internal payment absent from the imported statement.
- Finance Managers resolve exceptions manually with audit notes via `PATCH /api/v1/reconciliation/records/{id}/resolve`.

---

## 2. REST API Examples (Stage 4)

### 1. Initiate Payment (`POST /api/v1/payments`)
Headers: `Authorization: Bearer <jwt>`, `Idempotency-Key: pay-1001`
```json
{
  "orderId": 42,
  "paymentMethodType": "CARD",
  "paymentToken": "tok_visa_sandbox_4242",
  "gatewayProvider": "SANDBOX"
}
```
Response (`201 Created`):
```json
{
  "success": true,
  "message": "Payment processed",
  "data": {
    "id": 15,
    "orderId": 42,
    "gatewayTxnId": "SBX-8F12A93C11B2",
    "paymentTokenMasked": "****4242",
    "currency": "USD",
    "requestedAmount": 220.00,
    "capturedAmount": 220.00,
    "refundedAmount": 0.00,
    "remainingRefundableAmount": 220.00,
    "status": "SUCCESS"
  }
}
```
*(Sandbox test tokens: `tok_fail*` simulates `FAILED` / `CARD_DECLINED`; `tok_async*` stays `PROCESSING` until settled via signed webhook.)*

### 2. Receive Gateway Webhook (`POST /api/v1/payment-webhooks/SANDBOX`)
Header: `X-Webhook-Signature: sha256=<hmac_hex>`
```json
{
  "eventId": "evt_live_90123",
  "eventType": "PAYMENT_SUCCEEDED",
  "gatewayTxnId": "SBX-8F12A93C11B2"
}
```

### 3. Request Partial Refund (`POST /api/v1/refunds`)
Headers: `Authorization: Bearer <jwt>`, `Idempotency-Key: rf-1001`
```json
{
  "paymentId": 15,
  "amount": 50.00,
  "reason": "Damaged unit partial credit",
  "autoApprove": true
}
```

### 4. Download PDF Invoice (`GET /api/v1/invoices/{id}/pdf`)
Returns `Content-Type: application/pdf` binary attachment (`INV-2026-000001.pdf`).

### 5. Upload CSV Statement & Resolve Exception
- Upload: `POST /api/v1/reconciliation/import` (`multipart/form-data` with field `file=@statement.csv`)
- Resolve: `PATCH /api/v1/reconciliation/records/{recordId}/resolve`
```json
{
  "resolutionNotes": "Confirmed $21.00 bank settlement wire fee"
}
```
