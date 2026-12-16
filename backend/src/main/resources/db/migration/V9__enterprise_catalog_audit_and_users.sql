-- FlowOps 360: V9 - Product Image/Price History, Suppliers & Procurement Purchase Orders

ALTER TABLE products
    ADD COLUMN image_url VARCHAR(500) NULL;

CREATE TABLE product_price_history (
    id                BIGINT NOT NULL AUTO_INCREMENT,
    organization_id   BIGINT NOT NULL,
    product_id        BIGINT NOT NULL,
    old_cost_price    DECIMAL(15, 4) NULL,
    new_cost_price    DECIMAL(15, 4) NOT NULL,
    old_selling_price DECIMAL(15, 4) NULL,
    new_selling_price DECIMAL(15, 4) NOT NULL,
    changed_by        BIGINT NULL,
    reason            VARCHAR(255) NULL,
    created_at        TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    INDEX idx_pph_org_prod_created (organization_id, product_id, created_at),
    CONSTRAINT fk_pph_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_pph_product FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE suppliers (
    id              BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    code            VARCHAR(48) NOT NULL,
    name            VARCHAR(180) NOT NULL,
    contact_name    VARCHAR(150) NULL,
    email           VARCHAR(180) NOT NULL,
    phone           VARCHAR(32) NULL,
    lead_time_days  INT NOT NULL DEFAULT 7,
    status          VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    version         BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_supplier_org_code (organization_id, code),
    INDEX idx_supplier_org_status (organization_id, status),
    CONSTRAINT fk_supplier_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_orders (
    id              BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    po_number       VARCHAR(64) NOT NULL,
    supplier_id     BIGINT NOT NULL,
    warehouse_id    BIGINT NOT NULL,
    product_id      BIGINT NOT NULL,
    quantity        INT NOT NULL,
    unit_cost       DECIMAL(15, 4) NOT NULL,
    total_cost      DECIMAL(15, 4) NOT NULL,
    status          VARCHAR(24) NOT NULL DEFAULT 'ORDERED',
    notes           VARCHAR(500) NULL,
    expected_date   DATE NULL,
    received_at     TIMESTAMP(6) NULL,
    version         BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_po_org_number (organization_id, po_number),
    INDEX idx_po_org_status (organization_id, status, created_at),
    CONSTRAINT fk_po_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_po_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT fk_po_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_po_product FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
