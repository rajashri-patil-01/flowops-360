-- FlowOps 360: V3 - Orders, Reservations, Payments, Webhooks, Invoices, Shipments, Returns, Outbox

CREATE TABLE orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    order_number VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NULL,
    status VARCHAR(36) NOT NULL,
    payment_status VARCHAR(32) NOT NULL DEFAULT 'UNPAID',
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    subtotal_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    discount_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    shipping_address JSON NULL,
    notes VARCHAR(500),
    expires_at TIMESTAMP(6) NULL,
    confirmed_at TIMESTAMP(6) NULL,
    cancelled_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_orders_org_number UNIQUE (organization_id, order_number),
    CONSTRAINT uk_orders_org_idem UNIQUE (organization_id, idempotency_key),
    CONSTRAINT fk_orders_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (id)
) ENGINE=InnoDB;

CREATE INDEX idx_orders_org_status_time ON orders (organization_id, status, created_at DESC);
CREATE INDEX idx_orders_org_cust_time ON orders (organization_id, customer_id, created_at DESC);
CREATE INDEX idx_orders_expiry ON orders (status, expires_at);

CREATE TABLE order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    warehouse_id BIGINT NULL,
    sku_snapshot VARCHAR(64) NOT NULL,
    product_name_snapshot VARCHAR(200) NOT NULL,
    quantity INT NOT NULL,
    allocated_quantity INT NOT NULL DEFAULT 0,
    shipped_quantity INT NOT NULL DEFAULT 0,
    backordered_quantity INT NOT NULL DEFAULT 0,
    unit_price DECIMAL(15, 4) NOT NULL,
    discount_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    line_total DECIMAL(15, 2) NOT NULL,
    CONSTRAINT chk_order_item_qty CHECK (quantity > 0),
    CONSTRAINT fk_order_items_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_order_items_prod FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_order_items_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id)
) ENGINE=InnoDB;

CREATE INDEX idx_order_items_order ON order_items (order_id);

CREATE TABLE order_status_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    from_status VARCHAR(36) NULL,
    to_status VARCHAR(36) NOT NULL,
    reason VARCHAR(255),
    changed_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_osh_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_osh_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_osh_order_time ON order_status_history (order_id, created_at);

CREATE TABLE backorders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    requested_quantity INT NOT NULL,
    fulfilled_quantity INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_backorders_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_backorders_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_backorders_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT fk_backorders_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_backorders_org_prod_status ON backorders (organization_id, product_id, status);

CREATE TABLE stock_reservations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    batch_id BIGINT NULL,
    quantity INT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_res_qty CHECK (quantity > 0),
    CONSTRAINT fk_res_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_res_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_res_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT fk_res_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_res_prod FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_res_batch FOREIGN KEY (batch_id) REFERENCES inventory_batches (id)
) ENGINE=InnoDB;

CREATE INDEX idx_res_status_expiry ON stock_reservations (status, expires_at);
CREATE INDEX idx_res_order ON stock_reservations (order_id);

CREATE TABLE payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    gateway_provider VARCHAR(48) NOT NULL DEFAULT 'SANDBOX',
    gateway_txn_id VARCHAR(128),
    payment_method_type VARCHAR(48) NOT NULL,
    payment_token_masked VARCHAR(64),
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    authorized_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    captured_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    refunded_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(32) NOT NULL,
    failure_code VARCHAR(64),
    failure_reason VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_payments_org_idem UNIQUE (organization_id, idempotency_key),
    CONSTRAINT fk_payments_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB;

CREATE INDEX idx_payments_org_gw_txn ON payments (organization_id, gateway_txn_id);
CREATE INDEX idx_payments_order ON payments (order_id);

CREATE TABLE payment_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    payment_id BIGINT NOT NULL,
    transaction_type VARCHAR(32) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    gateway_reference VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    raw_gateway_status VARCHAR(64),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ptx_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_ptx_payment FOREIGN KEY (payment_id) REFERENCES payments (id)
) ENGINE=InnoDB;

CREATE TABLE webhook_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NULL,
    provider VARCHAR(48) NOT NULL,
    external_event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    signature_valid BOOLEAN NOT NULL,
    payload_json JSON NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'RECEIVED',
    retry_count INT NOT NULL DEFAULT 0,
    error_message VARCHAR(500),
    processed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_webhook_provider_evt UNIQUE (provider, external_event_id)
) ENGINE=InnoDB;

CREATE INDEX idx_webhook_status ON webhook_events (status, created_at);

CREATE TABLE invoice_sequences (
    organization_id BIGINT NOT NULL,
    fiscal_year INT NOT NULL,
    `last_value` BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (organization_id, fiscal_year),
    CONSTRAINT fk_inv_seq_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE TABLE invoices (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    invoice_number VARCHAR(64) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    subtotal_amount DECIMAL(15, 2) NOT NULL,
    discount_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(15, 2) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ISSUED',
    billing_snapshot JSON NULL,
    issued_at TIMESTAMP(6) NOT NULL,
    due_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_invoices_org_num UNIQUE (organization_id, invoice_number),
    CONSTRAINT uk_invoices_order UNIQUE (order_id),
    CONSTRAINT fk_invoices_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_invoices_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB;

CREATE TABLE shipments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    shipment_number VARCHAR(64) NOT NULL,
    carrier VARCHAR(80) NOT NULL,
    service_level VARCHAR(64),
    tracking_number VARCHAR(128),
    status VARCHAR(32) NOT NULL DEFAULT 'LABEL_CREATED',
    shipped_at TIMESTAMP(6) NULL,
    delivered_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_shipments_org_num UNIQUE (organization_id, shipment_number),
    CONSTRAINT fk_shipments_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_shipments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_shipments_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id)
) ENGINE=InnoDB;

CREATE INDEX idx_shipments_order ON shipments (order_id);

CREATE TABLE shipment_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    shipment_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    CONSTRAINT chk_ship_item_qty CHECK (quantity > 0),
    CONSTRAINT fk_ship_item_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_ship_item_hdr FOREIGN KEY (shipment_id) REFERENCES shipments (id) ON DELETE CASCADE,
    CONSTRAINT fk_ship_item_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id)
) ENGINE=InnoDB;

CREATE TABLE returns (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    return_number VARCHAR(64) NOT NULL,
    reason_code VARCHAR(48) NOT NULL,
    customer_notes VARCHAR(500),
    status VARCHAR(32) NOT NULL DEFAULT 'REQUESTED',
    inspection_notes VARCHAR(500),
    approved_by BIGINT NULL,
    inspected_by BIGINT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_returns_org_num UNIQUE (organization_id, return_number),
    CONSTRAINT fk_returns_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_returns_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB;

CREATE TABLE return_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    return_id BIGINT NOT NULL,
    order_item_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    inspection_condition VARCHAR(32) NULL,
    restocked_quantity INT NOT NULL DEFAULT 0,
    CONSTRAINT chk_ret_item_qty CHECK (quantity > 0),
    CONSTRAINT fk_ret_item_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_ret_item_hdr FOREIGN KEY (return_id) REFERENCES returns (id) ON DELETE CASCADE,
    CONSTRAINT fk_ret_item_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT fk_ret_item_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id)
) ENGINE=InnoDB;

CREATE TABLE refunds (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    payment_id BIGINT NOT NULL,
    return_id BIGINT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    gateway_refund_id VARCHAR(128),
    amount DECIMAL(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL,
    approved_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_refunds_org_idem UNIQUE (organization_id, idempotency_key),
    CONSTRAINT fk_refunds_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT fk_refunds_return FOREIGN KEY (return_id) REFERENCES returns (id)
) ENGINE=InnoDB;

CREATE TABLE reconciliation_batches (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    batch_reference VARCHAR(64) NOT NULL,
    source_filename VARCHAR(255),
    total_records INT NOT NULL DEFAULT 0,
    matched_count INT NOT NULL DEFAULT 0,
    discrepancy_count INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'IMPORTED',
    imported_by BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_recon_batch_ref UNIQUE (organization_id, batch_reference),
    CONSTRAINT fk_recon_batch_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE TABLE reconciliation_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    batch_id BIGINT NOT NULL,
    matched_payment_id BIGINT NULL,
    external_txn_id VARCHAR(128) NOT NULL,
    external_order_ref VARCHAR(128),
    external_amount DECIMAL(15, 2) NOT NULL,
    internal_amount DECIMAL(15, 2) NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    match_status VARCHAR(32) NOT NULL,
    resolution_notes VARCHAR(500),
    resolved_by BIGINT NULL,
    resolved_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_recon_rec_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_recon_rec_batch FOREIGN KEY (batch_id) REFERENCES reconciliation_batches (id) ON DELETE CASCADE,
    CONSTRAINT fk_recon_rec_pay FOREIGN KEY (matched_payment_id) REFERENCES payments (id)
) ENGINE=InnoDB;

CREATE INDEX idx_recon_org_batch_status ON reconciliation_records (organization_id, batch_id, match_status);
CREATE INDEX idx_recon_org_ext_txn ON reconciliation_records (organization_id, external_txn_id);

CREATE TABLE idempotency_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    request_path VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL,
    response_status INT NULL,
    response_body TEXT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_idem_scope UNIQUE (organization_id, idempotency_key, http_method, request_path),
    CONSTRAINT fk_idem_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE TABLE outbox_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    organization_id BIGINT NOT NULL,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    routing_key VARCHAR(100) NOT NULL,
    correlation_id VARCHAR(64),
    payload_json JSON NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    last_error VARCHAR(500),
    published_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_outbox_event_id UNIQUE (event_id),
    CONSTRAINT fk_outbox_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE INDEX idx_outbox_status_created ON outbox_events (status, created_at);

CREATE TABLE processed_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    consumer_group VARCHAR(80) NOT NULL,
    event_id VARCHAR(64) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_processed_consumer_evt UNIQUE (consumer_group, event_id)
) ENGINE=InnoDB;

CREATE TABLE event_processing_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    organization_id BIGINT NULL,
    event_type VARCHAR(80) NOT NULL,
    consumer_group VARCHAR(80) NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempt_number INT NOT NULL DEFAULT 1,
    error_message VARCHAR(500),
    duration_ms BIGINT,
    processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE INDEX idx_evt_logs_status_time ON event_processing_logs (status, processed_at DESC);
