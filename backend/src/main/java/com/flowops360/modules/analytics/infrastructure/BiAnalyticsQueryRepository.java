package com.flowops360.modules.analytics.infrastructure;

import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.BiDashboardResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.MonthlyTrendPoint;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.TopProductMetric;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.WarehousePerformanceMetric;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.modules.payment.domain.RefundStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tenant-isolated Business Intelligence aggregation queries across orders, inventory, payments, and refunds.
 */
@Repository
public class BiAnalyticsQueryRepository {

    private static final DateTimeFormatter YM_FMT = DateTimeFormatter.ofPattern("yyyy-MM").withZone(ZoneOffset.UTC);

    @PersistenceContext
    private EntityManager em;

    @Cacheable(
            cacheNames = "biDashboard",
            key = "#orgId + ':' + (#startDate != null ? #startDate : 'all') + ':' + (#endDate != null ? #endDate : 'all') + ':' + (#warehouseId != null ? #warehouseId : 'all')"
    )
    public BiDashboardResponse buildDashboard(Long orgId, LocalDate startDate, LocalDate endDate, Long warehouseId) {
        Instant startTs = startDate != null ? startDate.atStartOfDay().toInstant(ZoneOffset.UTC) : Instant.EPOCH;
        Instant endTs = endDate != null ? endDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC) : Instant.parse("2099-12-31T23:59:59Z");

        List<Order> orders = em.createQuery("""
                SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items
                WHERE o.organizationId = :orgId
                  AND o.createdAt >= :startTs AND o.createdAt < :endTs
                """, Order.class)
                .setParameter("orgId", orgId)
                .setParameter("startTs", startTs)
                .setParameter("endTs", endTs)
                .getResultList();

        long pendingOrders = 0;
        long completedOrders = 0;
        long totalOrders = 0;
        Map<Long, TopProductAcc> productMap = new HashMap<>();
        Map<String, TrendAcc> trendMap = new LinkedHashMap<>();

        for (Order o : orders) {
            boolean matchesWh = warehouseId == null || o.getItems().stream()
                    .anyMatch(i -> warehouseId.equals(i.getWarehouseId()));
            if (!matchesWh) {
                continue;
            }
            totalOrders++;
            if (o.getStatus() == OrderStatus.DELIVERED || o.getStatus() == OrderStatus.SHIPPED) {
                completedOrders++;
            } else if (o.getStatus() != OrderStatus.CANCELLED && o.getStatus() != OrderStatus.RETURNED) {
                pendingOrders++;
            }

            if (o.getStatus() != OrderStatus.CANCELLED) {
                String ym = YM_FMT.format(o.getCreatedAt());
                TrendAcc trend = trendMap.computeIfAbsent(ym, k -> new TrendAcc());
                trend.orderCount += 1;
                if ("PAID".equalsIgnoreCase(o.getPaymentStatus())) {
                    trend.revenue = trend.revenue.add(o.getTotalAmount());
                }

                for (OrderItem item : o.getItems()) {
                    if (warehouseId != null && !warehouseId.equals(item.getWarehouseId())) {
                        continue;
                    }
                    TopProductAcc acc = productMap.computeIfAbsent(item.getProductId(),
                            id -> new TopProductAcc(id, item.getSkuSnapshot(), item.getProductNameSnapshot()));
                    acc.unitsSold += item.getQuantity();
                    acc.revenue = acc.revenue.add(item.getLineTotal());
                }
            }
        }

        Object[] paymentAgg = em.createQuery("""
                SELECT COUNT(p),
                       COALESCE(SUM(CASE WHEN p.status IN :settledStatuses THEN 1L ELSE 0L END), 0L),
                       COALESCE(SUM(CASE WHEN p.status IN :settledStatuses THEN p.capturedAmount ELSE :zeroAmount END), :zeroAmount),
                       COALESCE(SUM(CASE WHEN p.status IN :settledStatuses THEN p.refundedAmount ELSE :zeroAmount END), :zeroAmount)
                FROM Payment p
                WHERE p.organizationId = :orgId
                  AND p.createdAt >= :startTs AND p.createdAt < :endTs
                """, Object[].class)
                .setParameter("orgId", orgId)
                .setParameter("settledStatuses", List.of(
                        PaymentStatus.SUCCESS,
                        PaymentStatus.PARTIALLY_REFUNDED,
                        PaymentStatus.REFUNDED
                ))
                .setParameter("zeroAmount", BigDecimal.ZERO)
                .setParameter("startTs", startTs)
                .setParameter("endTs", endTs)
                .getSingleResult();

        long totalPaymentsCount = paymentAgg[0] == null ? 0L : ((Number) paymentAgg[0]).longValue();
        long settledCount = paymentAgg[1] == null ? 0L : ((Number) paymentAgg[1]).longValue();
        BigDecimal totalRevenue = toBigDecimal(paymentAgg[2]);
        BigDecimal totalRefunded = toBigDecimal(paymentAgg[3]);

        Long completedRefundCount = em.createQuery("""
                SELECT COUNT(r) FROM Refund r
                WHERE r.organizationId = :orgId AND r.status = :status
                  AND r.createdAt >= :startTs AND r.createdAt < :endTs
                """, Long.class)
                .setParameter("orgId", orgId)
                .setParameter("status", RefundStatus.COMPLETED)
                .setParameter("startTs", startTs)
                .setParameter("endTs", endTs)
                .getSingleResult();

        double successRate = totalPaymentsCount == 0L
                ? 0.0
                : BigDecimal.valueOf(settledCount * 100.0 / totalPaymentsCount)
                        .setScale(2, RoundingMode.HALF_UP).doubleValue();

        // Warehouse & inventory valuation snapshot
        List<Object[]> invRows = em.createQuery("""
                SELECT w.id, w.code, w.name, i.onHandQuantity, i.reservedQuantity,
                       i.reorderLevelOverride, p.reorderLevel, p.costPrice
                FROM Inventory i
                JOIN Warehouse w ON w.id = i.warehouseId AND w.organizationId = i.organizationId
                JOIN Product p ON p.id = i.productId AND p.organizationId = i.organizationId
                WHERE i.organizationId = :orgId
                  AND (:whId IS NULL OR w.id = :whId)
                """, Object[].class)
                .setParameter("orgId", orgId)
                .setParameter("whId", warehouseId)
                .getResultList();

        BigDecimal totalValuation = BigDecimal.ZERO;
        long lowStockCount = 0;
        Map<Long, WhAcc> whMap = new LinkedHashMap<>();
        for (Object[] row : invRows) {
            Long whId = (Long) row[0];
            String whCode = (String) row[1];
            String whName = (String) row[2];
            int onHand = ((Number) row[3]).intValue();
            int reserved = ((Number) row[4]).intValue();
            Integer overrideLvl = (Integer) row[5];
            int prodLvl = ((Number) row[6]).intValue();
            BigDecimal cost = (BigDecimal) row[7];

            int avail = Math.max(0, onHand - reserved);
            int reorderLvl = overrideLvl != null ? overrideLvl : prodLvl;
            boolean low = avail <= reorderLvl;
            if (low) {
                lowStockCount++;
            }
            BigDecimal val = cost.multiply(BigDecimal.valueOf(onHand)).setScale(2, RoundingMode.HALF_UP);
            totalValuation = totalValuation.add(val);

            WhAcc whAcc = whMap.computeIfAbsent(whId, id -> new WhAcc(id, whCode, whName));
            whAcc.onHand += onHand;
            whAcc.reserved += reserved;
            whAcc.available += avail;
            if (low) {
                whAcc.lowStockSkus += 1;
            }
            whAcc.valuation = whAcc.valuation.add(val);
        }

        List<TopProductMetric> topProducts = productMap.values().stream()
                .sorted(Comparator.comparingLong((TopProductAcc a) -> a.unitsSold).reversed())
                .limit(10)
                .map(a -> new TopProductMetric(a.productId, a.sku, a.name, a.unitsSold, a.revenue))
                .toList();

        List<WarehousePerformanceMetric> whMetrics = whMap.values().stream()
                .map(w -> new WarehousePerformanceMetric(
                        w.id, w.code, w.name, w.onHand, w.reserved, w.available, w.lowStockSkus, w.valuation))
                .toList();

        List<MonthlyTrendPoint> trends = new ArrayList<>();
        trendMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> trends.add(new MonthlyTrendPoint(e.getKey(), e.getValue().orderCount, e.getValue().revenue)));

        BigDecimal netSales = totalRevenue.subtract(totalRefunded);
        return new BiDashboardResponse(
                totalRevenue.setScale(2, RoundingMode.HALF_UP),
                totalRefunded.setScale(2, RoundingMode.HALF_UP),
                netSales.setScale(2, RoundingMode.HALF_UP),
                pendingOrders,
                completedOrders,
                totalOrders,
                totalValuation.setScale(2, RoundingMode.HALF_UP),
                lowStockCount,
                successRate,
                (int) totalPaymentsCount,
                completedRefundCount != null ? completedRefundCount : 0L,
                topProducts,
                whMetrics,
                trends
        );
    }

    private static final class TopProductAcc {
        final Long productId;
        final String sku;
        final String name;
        long unitsSold;
        BigDecimal revenue = BigDecimal.ZERO;

        TopProductAcc(Long productId, String sku, String name) {
            this.productId = productId;
            this.sku = sku;
            this.name = name;
        }
    }

    private static final class WhAcc {
        final Long id;
        final String code;
        final String name;
        long onHand;
        long reserved;
        long available;
        long lowStockSkus;
        BigDecimal valuation = BigDecimal.ZERO;

        WhAcc(Long id, String code, String name) {
            this.id = id;
            this.code = code;
            this.name = name;
        }
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(value.toString());
    }

    private static final class TrendAcc {
        long orderCount;
        BigDecimal revenue = BigDecimal.ZERO;
    }
}
