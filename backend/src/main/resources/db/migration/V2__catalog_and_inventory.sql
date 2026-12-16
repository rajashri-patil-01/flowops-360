-- FlowOps 360: V2 - Customers, Product Catalog, Warehouses & Advanced Inventory Engine

CREATE TABLE customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    user_id BIGINT NULL,
    customer_code VARCHAR(48) NOT NULL,
    full_name VARCHAR(160) NOT NULL,
    company_name VARCHAR(160),
    email VARCHAR(180) NOT NULL,
    phone VARCHAR(32),
    tax_number VARCHAR(64),
    billing_address JSON NULL,
    shipping_address JSON NULL,
    credit_limit DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_customers_org_code UNIQUE (organization_id, customer_code),
    CONSTRAINT uk_customers_org_email UNIQUE (organization_id, email),
    CONSTRAINT fk_customers_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB;

CREATE INDEX idx_customers_org_status ON customers (organization_id, status);

CREATE TABLE categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    parent_id BIGINT NULL,
    name VARCHAR(120) NOT NULL,
    slug VARCHAR(140) NOT NULL,
    description VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_categories_org_slug UNIQUE (organization_id, slug),
    CONSTRAINT fk_categories_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_categories_parent FOREIGN KEY (parent_id) REFERENCES categories (id)
) ENGINE=InnoDB;

CREATE TABLE products (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    category_id BIGINT NULL,
    sku VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    cost_price DECIMAL(15, 4) NOT NULL,
    selling_price DECIMAL(15, 4) NOT NULL,
    tax_rate DECIMAL(6, 4) NOT NULL DEFAULT 0.0000,
    unit_of_measure VARCHAR(24) NOT NULL DEFAULT 'UNIT',
    reorder_level INT NOT NULL DEFAULT 10,
    track_batches BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_products_org_sku UNIQUE (organization_id, sku),
    CONSTRAINT chk_products_prices CHECK (cost_price >= 0 AND selling_price >= 0 AND tax_rate >= 0),
    CONSTRAINT fk_products_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id)
) ENGINE=InnoDB;

CREATE INDEX idx_products_org_active_cat ON products (organization_id, active, category_id);

CREATE TABLE warehouses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(150) NOT NULL,
    address JSON NULL,
    fulfillment_priority INT NOT NULL DEFAULT 100,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_warehouses_org_code UNIQUE (organization_id, code),
    CONSTRAINT fk_warehouses_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE INDEX idx_warehouses_org_priority ON warehouses (organization_id, active, fulfillment_priority);

CREATE TABLE inventory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_inventory_wh_prod UNIQUE (warehouse_id, product_id),
    CONSTRAINT chk_inventory_non_negative CHECK (on_hand_quantity >= 0 AND reserved_quantity >= 0 AND reserved_quantity <= on_hand_quantity),
    CONSTRAINT fk_inventory_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_inventory_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_inventory_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_inventory_org_prod ON inventory (organization_id, product_id);

CREATE TABLE inventory_batches (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    inventory_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    batch_number VARCHAR(64) NOT NULL,
    manufacture_date DATE NULL,
    expiry_date DATE NULL,
    unit_cost DECIMAL(15, 4) NOT NULL,
    on_hand_quantity INT NOT NULL DEFAULT 0,
    reserved_quantity INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_batch_wh_prod_lot UNIQUE (warehouse_id, product_id, batch_number),
    CONSTRAINT chk_batch_qty CHECK (on_hand_quantity >= 0 AND reserved_quantity >= 0 AND reserved_quantity <= on_hand_quantity),
    CONSTRAINT fk_batch_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_batch_inv FOREIGN KEY (inventory_id) REFERENCES inventory (id),
    CONSTRAINT fk_batch_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_batch_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_batch_fefo ON inventory_batches (organization_id, warehouse_id, product_id, expiry_date);

CREATE TABLE stock_adjustments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    batch_id BIGINT NULL,
    quantity_delta INT NOT NULL,
    reason_code VARCHAR(48) NOT NULL,
    notes VARCHAR(500),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by BIGINT NOT NULL,
    approved_by BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_adj_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_adj_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_adj_prod FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_adj_batch FOREIGN KEY (batch_id) REFERENCES inventory_batches (id)
) ENGINE=InnoDB;

CREATE INDEX idx_adj_org_status ON stock_adjustments (organization_id, status, created_at DESC);

CREATE TABLE inventory_counts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    count_number VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'IN_PROGRESS',
    initiated_by BIGINT NOT NULL,
    completed_by BIGINT NULL,
    completed_at TIMESTAMP(6) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_inv_count_num UNIQUE (organization_id, count_number),
    CONSTRAINT fk_inv_count_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_inv_count_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id)
) ENGINE=InnoDB;

CREATE TABLE inventory_count_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    count_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    system_quantity INT NOT NULL,
    counted_quantity INT NOT NULL,
    variance_quantity INT NOT NULL,
    reconciled BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_count_item_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_count_item_hdr FOREIGN KEY (count_id) REFERENCES inventory_counts (id) ON DELETE CASCADE,
    CONSTRAINT fk_count_item_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE TABLE stock_movements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    batch_id BIGINT NULL,
    movement_type VARCHAR(40) NOT NULL,
    quantity_delta INT NOT NULL,
    balance_after INT NOT NULL,
    reference_type VARCHAR(48),
    reference_id BIGINT NULL,
    reason VARCHAR(255),
    actor_user_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_mov_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_mov_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_mov_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_mov_org_prod_time ON stock_movements (organization_id, product_id, created_at DESC);
CREATE INDEX idx_mov_ref ON stock_movements (reference_type, reference_id);
