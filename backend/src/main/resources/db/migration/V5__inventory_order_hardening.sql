-- FlowOps 360: V5 - Inventory Damaged Stock, Warehouse Reorder Threshold, Audit/Outbox Hardening & Query Indexes

ALTER TABLE inventory ADD COLUMN damaged_quantity INT NOT NULL DEFAULT 0;
ALTER TABLE inventory ADD COLUMN reorder_level_override INT NULL;
ALTER TABLE inventory ADD CONSTRAINT chk_inventory_damaged_non_negative CHECK (damaged_quantity >= 0);

CREATE INDEX idx_inventory_org_wh_stock ON inventory (organization_id, warehouse_id, on_hand_quantity, reserved_quantity);

ALTER TABLE stock_movements ADD CONSTRAINT fk_mov_batch FOREIGN KEY (batch_id) REFERENCES inventory_batches (id);
ALTER TABLE stock_movements ADD CONSTRAINT fk_mov_actor FOREIGN KEY (actor_user_id) REFERENCES users (id);

CREATE INDEX idx_mov_org_wh_time ON stock_movements (organization_id, warehouse_id, created_at DESC);

ALTER TABLE inventory_count_items ADD COLUMN batch_id BIGINT NULL;
ALTER TABLE inventory_count_items ADD CONSTRAINT fk_count_item_batch FOREIGN KEY (batch_id) REFERENCES inventory_batches (id);
ALTER TABLE inventory_count_items ADD CONSTRAINT uk_count_item_prod UNIQUE (count_id, product_id);

ALTER TABLE outbox_events ADD COLUMN event_version INT NOT NULL DEFAULT 1;
ALTER TABLE outbox_events ADD COLUMN next_retry_at TIMESTAMP(6) NULL;

CREATE INDEX idx_outbox_poll ON outbox_events (status, next_retry_at, created_at);
CREATE INDEX idx_audit_org_time ON audit_logs (organization_id, created_at DESC);
CREATE INDEX idx_payments_org_status_time ON payments (organization_id, status, created_at DESC);
CREATE INDEX idx_shipments_org_tracking ON shipments (organization_id, tracking_number);
