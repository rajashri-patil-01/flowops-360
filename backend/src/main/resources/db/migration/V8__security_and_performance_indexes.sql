-- FlowOps 360: V8 - Stage 8+9 Account Lockout Hardening & Composite Performance Indexes

ALTER TABLE users ADD COLUMN failed_login_attempts INT NOT NULL DEFAULT 0;

CREATE INDEX idx_orders_org_status_created ON orders (organization_id, status, created_at DESC);
CREATE INDEX idx_payments_org_status_created ON payments (organization_id, status, created_at DESC);
CREATE INDEX idx_outbox_status_next_retry ON outbox_events (status, next_retry_at, created_at);
CREATE INDEX idx_inv_org_prod_wh ON inventory (organization_id, product_id, warehouse_id);
