import math
from datetime import datetime, timedelta, timezone
from typing import List

import numpy as np

from app.schemas import (
    InventoryIntelligenceRequest,
    InventoryIntelligenceResponse,
    InventoryRecommendationItem,
)


def compute_inventory_recommendations(request: InventoryIntelligenceRequest) -> InventoryIntelligenceResponse:
    recommendations: List[InventoryRecommendationItem] = []
    today = datetime.now(timezone.utc).date()

    for item in request.items:
        sales = [max(0.0, float(x)) for x in item.daily_sales_last_30d]
        has_sales_history = len(sales) >= 7
        avg_daily = float(np.mean(sales)) if sales else 0.0
        std_daily = float(np.std(sales, ddof=0)) if len(sales) > 1 else 0.0

        safety_stock = int(math.ceil(request.service_level_z * std_daily * math.sqrt(request.lead_time_days)))
        safety_stock = max(safety_stock, item.reorder_level)
        reorder_point = int(math.ceil(avg_daily * request.lead_time_days + safety_stock))

        if avg_daily > 0.01:
            days_to_depletion = round(item.available_stock / avg_daily, 1)
            depletion_date = today + timedelta(days=int(math.ceil(days_to_depletion)))
        else:
            days_to_depletion = None
            depletion_date = None

        target_cover_qty = int(math.ceil(avg_daily * 30.0 + safety_stock))
        recommended_qty = max(0, target_cover_qty - item.available_stock)

        if item.available_stock <= item.reorder_level or (days_to_depletion is not None and days_to_depletion <= request.lead_time_days):
            rec_type = "CRITICAL_LOW_STOCK"
            reason = (
                f"Available stock ({item.available_stock}) is at/below lead-time demand "
                f"(depletion in {days_to_depletion if days_to_depletion is not None else 0} days)."
            )
        elif item.available_stock <= reorder_point and avg_daily > 0.05:
            rec_type = "REORDER_RECOMMENDED"
            reason = (
                f"Available stock ({item.available_stock}) fell below calculated reorder point ({reorder_point}); "
                f"suggest ordering {recommended_qty} units."
            )
        elif avg_daily < 0.1 and item.available_stock > max(item.reorder_level * 4, 20):
            rec_type = "SLOW_MOVING"
            recommended_qty = 0
            reason = f"Low 30-day velocity ({round(avg_daily, 2)}/day) with {item.available_stock} units on hand."
        elif days_to_depletion is not None and days_to_depletion > 120:
            rec_type = "OVERSTOCK"
            recommended_qty = 0
            reason = f"Estimated {days_to_depletion} days of supply (>120d threshold); pause replenishment."
        else:
            rec_type = "HEALTHY"
            recommended_qty = 0
            reason = "Stock level is aligned with 30-day demand velocity and safety buffer."

        recommendations.append(
            InventoryRecommendationItem(
                warehouse_id=item.warehouse_id,
                warehouse_code=item.warehouse_code,
                product_id=item.product_id,
                sku=item.sku,
                recommendation_type=rec_type,
                avg_daily_demand=round(avg_daily, 3),
                estimated_days_to_depletion=days_to_depletion,
                estimated_depletion_date=depletion_date,
                suggested_safety_stock=safety_stock,
                suggested_reorder_point=reorder_point,
                recommended_reorder_qty=recommended_qty,
                confidence="MEDIUM" if has_sales_history else "LOW",
                reason=reason,
                requires_human_approval=True,
            )
        )

    return InventoryIntelligenceResponse(
        organization_id=request.organization_id,
        generated_at=datetime.now(timezone.utc),
        recommendations=recommendations,
    )
