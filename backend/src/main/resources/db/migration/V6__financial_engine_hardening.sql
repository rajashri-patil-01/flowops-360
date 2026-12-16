-- FlowOps 360: V6 - Stage 4 Financial Engine (Payment Attempts, Webhooks, Invoice Items, Credit Notes & Reconciliation Enhancements)

ALTER TABLE payments ADD COLUMN requested_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE payments ADD COLUMN expires_at TIMESTAMP(6) NULL;

CREATE TABLE payment_attempts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    payment_id BIGINT NOT NULL,
    attempt_number INT NOT NULL,
    gateway_provider VARCHAR(48) NOT NULL,
    gateway_reference VARCHAR(128),
    payment_method_type VARCHAR(48) NOT NULL,
    status VARCHAR(32) NOT NULL,
    failure_code VARCHAR(64),
    failure_reason VARCHAR(255),
    expires_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_payment_attempt_num UNIQUE (payment_id, attempt_number),
    CONSTRAINT fk_pa_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_pa_payment FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_pa_status_expiry ON payment_attempts (status, expires_at);

CREATE TABLE payment_webhooks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NULL,
    payment_id BIGINT NULL,
    provider VARCHAR(48) NOT NULL,
    external_event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    signature_header VARCHAR(255),
    signature_valid BOOLEAN NOT NULL,
    payload_json JSON NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'RECEIVED',
    retry_count INT NOT NULL DEFAULT 0,
    error_message VARCHAR(500),
    processed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_pw_provider_evt UNIQUE (provider, external_event_id),
    CONSTRAINT fk_pw_payment FOREIGN KEY (payment_id) REFERENCES payments (id)
) ENGINE=InnoDB;

CREATE INDEX idx_pw_status_created ON payment_webhooks (status, created_at);

ALTER TABLE refunds ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE refunds ADD COLUMN approved_at TIMESTAMP(6) NULL;
ALTER TABLE refunds ADD COLUMN rejection_reason VARCHAR(255) NULL;

ALTER TABLE invoices ADD COLUMN payment_id BIGINT NULL;
ALTER TABLE invoices ADD COLUMN cancelled_at TIMESTAMP(6) NULL;
ALTER TABLE invoices ADD COLUMN cancellation_reason VARCHAR(255) NULL;
ALTER TABLE invoices ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE invoices ADD CONSTRAINT fk_invoices_payment FOREIGN KEY (payment_id) REFERENCES payments (id);
CREATE INDEX idx_invoices_org_status_issued ON invoices (organization_id, status, issued_at DESC);

CREATE TABLE invoice_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    order_item_id BIGINT NULL,
    sku VARCHAR(64) NOT NULL,
    description VARCHAR(200) NOT NULL,
    quantity INT NOT NULL,
    unit_price DECIMAL(15, 4) NOT NULL,
    discount_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    line_total DECIMAL(15, 2) NOT NULL,
    CONSTRAINT fk_ii_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_ii_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE credit_notes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    refund_id BIGINT NULL,
    credit_note_number VARCHAR(64) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ISSUED',
    issued_by BIGINT NULL,
    issued_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_cn_org_num UNIQUE (organization_id, credit_note_number),
    CONSTRAINT fk_cn_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_cn_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_cn_refund FOREIGN KEY (refund_id) REFERENCES refunds (id)
) ENGINE=InnoDB;

ALTER TABLE reconciliation_records ADD COLUMN external_currency VARCHAR(3) NOT NULL DEFAULT 'USD';
ALTER TABLE reconciliation_records ADD COLUMN external_txn_date DATE NULL;
ALTER TABLE reconciliation_records ADD COLUMN discrepancy_type VARCHAR(48) NULL;
