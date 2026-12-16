-- FlowOps 360: V8 - Deduplicate legacy GROWTH plan and set realistic Indian INR SaaS tier pricing

UPDATE subscription_plans
SET active = FALSE
WHERE code = 'GROWTH';

UPDATE subscription_plans
SET monthly_price = 1499.00,
    annual_price = 14990.00
WHERE code = 'STARTER';

UPDATE subscription_plans
SET monthly_price = 4999.00,
    annual_price = 49990.00
WHERE code = 'PROFESSIONAL';

UPDATE subscription_plans
SET monthly_price = 14999.00,
    annual_price = 149990.00
WHERE code = 'ENTERPRISE';
