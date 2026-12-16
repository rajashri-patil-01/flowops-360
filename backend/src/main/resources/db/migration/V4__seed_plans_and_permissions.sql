-- FlowOps 360: V4 - Seed System Subscription Plans, Features, Global Permissions & Platform Roles

INSERT INTO subscription_plans (code, name, description, monthly_price, annual_price, max_users, max_warehouses, max_monthly_orders, trial_days, active)
VALUES
('TRIAL', '14-Day Enterprise Trial', 'Full evaluation trial for new organizations', 0.00, 0.00, 10, 2, 500, 14, TRUE),
('STARTER', 'Starter', 'Core order-to-cash and inventory for growing SMBs', 49.00, 490.00, 15, 2, 2000, 14, TRUE),
('GROWTH', 'Growth', 'Multi-warehouse fulfillment, reconciliation & BI reports', 149.00, 1490.00, 50, 10, 25000, 14, TRUE),
('ENTERPRISE', 'Enterprise', 'Unlimited scale, Python AI forecasting & dedicated SLAs', 499.00, 4990.00, 500, 100, 500000, 30, TRUE);

INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT id, 'MULTI_WAREHOUSE', TRUE FROM subscription_plans WHERE code IN ('TRIAL', 'GROWTH', 'ENTERPRISE');
INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT id, 'PAYMENT_RECONCILIATION', TRUE FROM subscription_plans WHERE code IN ('TRIAL', 'GROWTH', 'ENTERPRISE');
INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT id, 'WEBHOOKS', TRUE FROM subscription_plans WHERE code IN ('TRIAL', 'GROWTH', 'ENTERPRISE');
INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT id, 'PDF_EXPORT', TRUE FROM subscription_plans WHERE code IN ('TRIAL', 'STARTER', 'GROWTH', 'ENTERPRISE');
INSERT INTO plan_features (plan_id, feature_code, enabled)
SELECT id, 'ANALYTICS_AI', TRUE FROM subscription_plans WHERE code IN ('TRIAL', 'ENTERPRISE');

INSERT INTO permissions (code, module, description) VALUES
('ORG:MANAGE_ALL', 'TENANT', 'Manage all organizations on the platform'),
('ORG:READ_SELF', 'TENANT', 'View own organization profile and subscription'),
('ORG:UPDATE_SELF', 'TENANT', 'Update own organization configuration'),
('USER:MANAGE', 'IDENTITY', 'Create, update, and lock organization users'),
('ROLE:ASSIGN', 'IDENTITY', 'Assign roles to organization users'),
('CUSTOMER:CREATE', 'CUSTOMER', 'Create customer records'),
('CUSTOMER:UPDATE', 'CUSTOMER', 'Update customer records'),
('CUSTOMER:READ', 'CUSTOMER', 'Read customer records and order history'),
('PRODUCT:WRITE', 'CATALOG', 'Create and edit categories and products'),
('PRODUCT:READ', 'CATALOG', 'Read product catalog and availability'),
('WAREHOUSE:WRITE', 'INVENTORY', 'Create and update warehouses'),
('WAREHOUSE:READ', 'INVENTORY', 'View warehouses'),
('INVENTORY:ADJUST', 'INVENTORY', 'Request stock adjustments'),
('INVENTORY:APPROVE_ADJUSTMENT', 'INVENTORY', 'Approve or reject stock adjustments'),
('INVENTORY:TRANSFER', 'INVENTORY', 'Transfer stock across warehouses'),
('INVENTORY:COUNT', 'INVENTORY', 'Conduct and reconcile physical inventory counts'),
('INVENTORY:READ', 'INVENTORY', 'View stock levels and movement ledger'),
('ORDER:CREATE', 'ORDER', 'Create new orders'),
('ORDER:CONFIRM', 'ORDER', 'Confirm orders and reserve inventory'),
('ORDER:MODIFY', 'ORDER', 'Modify unshipped orders'),
('ORDER:CANCEL', 'ORDER', 'Cancel orders and release stock'),
('ORDER:READ', 'ORDER', 'View orders and status history'),
('PAYMENT:INITIATE', 'PAYMENT', 'Authorize and capture payments'),
('PAYMENT:READ', 'PAYMENT', 'View payment records and transactions'),
('REFUND:PROCESS', 'PAYMENT', 'Approve and process full or partial refunds'),
('INVOICE:READ', 'INVOICE', 'View and download PDF invoices'),
('SHIPMENT:CREATE', 'FULFILLMENT', 'Create shipments and pack orders'),
('SHIPMENT:UPDATE', 'FULFILLMENT', 'Update shipment tracking and delivery status'),
('SHIPMENT:READ', 'FULFILLMENT', 'View shipments'),
('RETURN:REQUEST', 'RETURNS', 'Submit return requests'),
('RETURN:APPROVE', 'RETURNS', 'Approve or reject return requests'),
('RETURN:INSPECT', 'RETURNS', 'Inspect returned goods and trigger restocking'),
('RECONCILIATION:IMPORT', 'RECONCILIATION', 'Import payment statements and run reconciliation'),
('RECONCILIATION:RESOLVE', 'RECONCILIATION', 'Resolve reconciliation discrepancies'),
('ANALYTICS:READ', 'ANALYTICS', 'View BI dashboards and export reports'),
('AUDIT_LOG:READ', 'SECURITY', 'View security and compliance audit logs'),
('EVENT:MONITOR', 'EVENT', 'Monitor outbox and failed event processing logs');

-- System-level role catalog (organization_id IS NULL indicates platform template roles)
INSERT INTO roles (organization_id, name, description, is_system) VALUES
(NULL, 'SUPER_ADMIN', 'Platform administrator across all organizations', TRUE),
(NULL, 'ORGANIZATION_ADMIN', 'Full administrator within a single organization', TRUE),
(NULL, 'SALES_MANAGER', 'Manages customers, orders, and sales analytics', TRUE),
(NULL, 'INVENTORY_MANAGER', 'Manages products, warehouses, adjustments, transfers, and counts', TRUE),
(NULL, 'WAREHOUSE_STAFF', 'Executes picking, packing, shipments, and return inspections', TRUE),
(NULL, 'FINANCE_MANAGER', 'Manages payments, refunds, invoices, and reconciliation', TRUE),
(NULL, 'CUSTOMER', 'Self-service customer portal access', TRUE);

-- SUPER_ADMIN gets all permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.name = 'SUPER_ADMIN';

-- ORGANIZATION_ADMIN gets all org-scoped permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'ORGANIZATION_ADMIN' AND p.code <> 'ORG:MANAGE_ALL';

-- SALES_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('CUSTOMER:CREATE','CUSTOMER:UPDATE','CUSTOMER:READ','PRODUCT:READ','WAREHOUSE:READ','INVENTORY:READ',
              'ORDER:CREATE','ORDER:CONFIRM','ORDER:MODIFY','ORDER:CANCEL','ORDER:READ','PAYMENT:INITIATE',
              'PAYMENT:READ','INVOICE:READ','SHIPMENT:READ','RETURN:REQUEST','RETURN:APPROVE','ANALYTICS:READ')
WHERE r.name = 'SALES_MANAGER';

-- INVENTORY_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('PRODUCT:WRITE','PRODUCT:READ','WAREHOUSE:WRITE','WAREHOUSE:READ','INVENTORY:ADJUST',
              'INVENTORY:APPROVE_ADJUSTMENT','INVENTORY:TRANSFER','INVENTORY:COUNT','INVENTORY:READ',
              'ORDER:READ','SHIPMENT:READ','RETURN:INSPECT','ANALYTICS:READ')
WHERE r.name = 'INVENTORY_MANAGER';

-- WAREHOUSE_STAFF
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('PRODUCT:READ','WAREHOUSE:READ','INVENTORY:TRANSFER','INVENTORY:COUNT','INVENTORY:READ',
              'ORDER:READ','SHIPMENT:CREATE','SHIPMENT:UPDATE','SHIPMENT:READ','RETURN:INSPECT')
WHERE r.name = 'WAREHOUSE_STAFF';

-- FINANCE_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('CUSTOMER:READ','PRODUCT:READ','WAREHOUSE:READ','INVENTORY:READ','ORDER:READ',
              'PAYMENT:INITIATE','PAYMENT:READ','REFUND:PROCESS','INVOICE:READ','SHIPMENT:READ',
              'RECONCILIATION:IMPORT','RECONCILIATION:RESOLVE','ANALYTICS:READ','AUDIT_LOG:READ')
WHERE r.name = 'FINANCE_MANAGER';

-- CUSTOMER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p
ON p.code IN ('PRODUCT:READ','ORDER:CREATE','ORDER:CANCEL','ORDER:READ','PAYMENT:INITIATE','PAYMENT:READ',
              'INVOICE:READ','SHIPMENT:READ','RETURN:REQUEST')
WHERE r.name = 'CUSTOMER';
