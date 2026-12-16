-- FlowOps 360: V7 - Stage 6 Multi-Tenant SaaS Plans, Usage Extensions, BI & AI Intelligence Tables

ALTER TABLE tenant_subscriptions ADD COLUMN auto_renew BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE tenant_subscriptions ADD COLUMN version_notes VARCHAR(255) NULL;

ALTER TABLE billing_history ADD COLUMN billing_provider VARCHAR(48) NOT NULL DEFAULT 'SANDBOX';
ALTER TABLE billing_history ADD COLUMN description VARCHAR(255) NULL;

ALTER TABLE usage_metrics ADD COLUMN ai_calls_count BIGINT NOT NULL DEFAULT 0;

-- Align subscription plans with Stage 6 tiers (STARTER, PROFESSIONAL, ENTERPRISE) while preserving TRIAL & GROWTH
INSERT INTO subscription_plans (code, name, description, monthly_price, annual_price, max_users, max_warehouses, max_monthly_orders, trial_days, active)
SELECT 'PROFESSIONAL', 'Professional', 'Advanced multi-warehouse inventory, reconciliation & BI analytics', 149.00, 1490.00, 50, 10, 25000, 14, TRUE
WHERE NOT EXISTS (SELECT 1 FROM subscription_plans WHERE code = 'PROFESSIONAL');

-- Ensure Stage 6 feature matrix across plans
INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT sp.id, f.code, TRUE
FROM subscription_plans sp
CROSS JOIN (
    SELECT 'BASIC_INVENTORY' AS code
    UNION ALL SELECT 'BASIC_ORDERS'
) f
WHERE sp.code IN ('STARTER', 'PROFESSIONAL', 'GROWTH', 'ENTERPRISE', 'TRIAL')
  AND NOT EXISTS (
    SELECT 1 FROM plan_features pf WHERE pf.plan_id = sp.id AND pf.feature_code = f.code
  );

INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT sp.id, f.code, TRUE
FROM subscription_plans sp
CROSS JOIN (
    SELECT 'MULTI_WAREHOUSE' AS code
    UNION ALL SELECT 'PAYMENT_RECONCILIATION'
    UNION ALL SELECT 'WEBHOOKS'
    UNION ALL SELECT 'PDF_EXPORT'
    UNION ALL SELECT 'BI_ANALYTICS'
    UNION ALL SELECT 'REPORT_EXPORT'
) f
WHERE sp.code IN ('PROFESSIONAL', 'GROWTH', 'ENTERPRISE', 'TRIAL')
  AND NOT EXISTS (
    SELECT 1 FROM plan_features pf WHERE pf.plan_id = sp.id AND pf.feature_code = f.code
  );

INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT sp.id, f.code, TRUE
FROM subscription_plans sp
CROSS JOIN (
    SELECT 'ANALYTICS_AI' AS code
    UNION ALL SELECT 'CUSTOM_PERMISSIONS'
) f
WHERE sp.code IN ('ENTERPRISE', 'TRIAL')
  AND NOT EXISTS (
    SELECT 1 FROM plan_features pf WHERE pf.plan_id = sp.id AND pf.feature_code = f.code
  );

-- Seed additional Stage 6 SaaS & Reporting permissions
INSERT INTO permissions (code, module, description)
SELECT 'SUBSCRIPTION:MANAGE', 'SAAS', 'Manage organization subscription plans and billing'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'SUBSCRIPTION:MANAGE');

INSERT INTO permissions (code, module, description)
SELECT 'BILLING:READ', 'SAAS', 'View organization subscription billing history'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'BILLING:READ');

INSERT INTO permissions (code, module, description)
SELECT 'REPORT:EXPORT', 'ANALYTICS', 'Generate and export CSV/PDF business intelligence reports'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'REPORT:EXPORT');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('SUBSCRIPTION:MANAGE', 'BILLING:READ', 'REPORT:EXPORT')
WHERE r.name IN ('SUPER_ADMIN', 'ORGANIZATION_ADMIN')
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('BILLING:READ', 'REPORT:EXPORT')
WHERE r.name = 'FINANCE_MANAGER'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code = 'REPORT:EXPORT'
WHERE r.name IN ('SALES_MANAGER', 'INVENTORY_MANAGER')
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

-- AI & BI Persistence Tables
CREATE TABLE forecast_model_versions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    model_name VARCHAR(80) NOT NULL,
    model_version VARCHAR(64) NOT NULL,
    baseline_name VARCHAR(80) NOT NULL,
    train_observations INT NOT NULL DEFAULT 0,
    test_observations INT NOT NULL DEFAULT 0,
    baseline_mae DECIMAL(12, 4) NULL,
    selected_mae DECIMAL(12, 4) NULL,
    wape DECIMAL(10, 4) NULL,
    sufficient_data BOOLEAN NOT NULL DEFAULT FALSE,
    confidence_level VARCHAR(24) NOT NULL,
    notes VARCHAR(500),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_fmv_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_fmv_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_fmv_org_prod_time ON forecast_model_versions (organization_id, product_id, created_at DESC);

CREATE TABLE demand_forecasts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    model_version_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    sku VARCHAR(64) NOT NULL,
    frequency VARCHAR(24) NOT NULL,
    horizon_days INT NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    predicted_quantity DECIMAL(14, 2) NOT NULL,
    lower_bound DECIMAL(14, 2) NOT NULL,
    upper_bound DECIMAL(14, 2) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_df_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_df_mv FOREIGN KEY (model_version_id) REFERENCES forecast_model_versions (id) ON DELETE CASCADE,
    CONSTRAINT fk_df_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_df_org_prod_period ON demand_forecasts (organization_id, product_id, period_start);

CREATE TABLE inventory_recommendations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    warehouse_code VARCHAR(40) NOT NULL,
    product_id BIGINT NOT NULL,
    sku VARCHAR(64) NOT NULL,
    recommendation_type VARCHAR(40) NOT NULL,
    avg_daily_demand DECIMAL(12, 3) NOT NULL DEFAULT 0.000,
    estimated_days_to_depletion DECIMAL(10, 1) NULL,
    estimated_depletion_date DATE NULL,
    suggested_safety_stock INT NOT NULL DEFAULT 0,
    suggested_reorder_point INT NOT NULL DEFAULT 0,
    recommended_reorder_qty INT NOT NULL DEFAULT 0,
    confidence VARCHAR(24) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    reviewed_by BIGINT NULL,
    reviewed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ir_org FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_ir_wh FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_ir_prod FOREIGN KEY (product_id) REFERENCES products (id)
) ENGINE=InnoDB;

CREATE INDEX idx_ir_org_status ON inventory_recommendations (organization_id, status, created_at DESC);

CREATE TABLE anomaly_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_id BIGINT NOT NULL,
    anomaly_type VARCHAR(48) NOT NULL,
    severity VARCHAR(24) NOT NULL,
    score DECIMAL(6, 3) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
    reviewed_by BIGINT NULL,
    review_notes VARCHAR(500) NULL,
    reviewed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ar_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE INDEX idx_ar_org_status ON anomaly_records (organization_id, status, created_at DESC);

CREATE TABLE analytics_jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    job_type VARCHAR(48) NOT NULL,
    status VARCHAR(24) NOT NULL,
    triggered_by BIGINT NULL,
    summary_json JSON NULL,
    error_message VARCHAR(500) NULL,
    started_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    completed_at TIMESTAMP(6) NULL,
    CONSTRAINT fk_aj_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE INDEX idx_aj_org_started ON analytics_jobs (organization_id, started_at DESC);

CREATE TABLE report_exports (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    report_type VARCHAR(48) NOT NULL,
    export_format VARCHAR(16) NOT NULL,
    filename VARCHAR(180) NOT NULL,
    parameters_json JSON NULL,
    row_count INT NOT NULL DEFAULT 0,
    requested_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_re_org FOREIGN KEY (organization_id) REFERENCES organizations (id)
) ENGINE=InnoDB;

CREATE INDEX idx_re_org_created ON report_exports (organization_id, created_at DESC);
