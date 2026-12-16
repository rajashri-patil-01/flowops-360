package com.flowops360.modules.analytics.application.dto;

import com.flowops360.modules.analytics.domain.AnalyticsJob;
import com.flowops360.modules.analytics.domain.AnomalyRecord;
import com.flowops360.modules.analytics.domain.DemandForecast;
import com.flowops360.modules.analytics.domain.ForecastModelVersion;
import com.flowops360.modules.analytics.domain.InventoryRecommendation;
import com.flowops360.modules.analytics.domain.ReportExport;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record TriggerForecastRequest(
            @NotNull Long productId,
            @Min(7) @Max(180) Integer horizonDays,
            String frequency
    ) {
    }

    public record TriggerInventoryIntelRequest(
            @Min(1) @Max(90) Integer leadTimeDays
    ) {
    }

    public record ReviewDecisionRequest(
            @NotBlank String status,
            @Size(max = 500) String notes
    ) {
    }

    public record GenerateReportRequest(
            @NotBlank String reportType,
            @NotBlank String format,
            LocalDate startDate,
            LocalDate endDate,
            Long warehouseId
    ) {
    }

    public record TopProductMetric(
            Long productId,
            String sku,
            String productName,
            long unitsSold,
            BigDecimal grossRevenue
    ) {
    }

    public record WarehousePerformanceMetric(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            long totalOnHandUnits,
            long totalReservedUnits,
            long availableUnits,
            long lowStockSkus,
            BigDecimal inventoryCostValuation
    ) {
    }

    public record MonthlyTrendPoint(
            String monthYm,
            long orderCount,
            BigDecimal revenueAmount
    ) {
    }

    public record BiDashboardResponse(
            BigDecimal totalRevenue,
            BigDecimal totalRefunded,
            BigDecimal netSales,
            long pendingOrders,
            long completedOrders,
            long totalOrders,
            BigDecimal inventoryValuation,
            long lowStockProducts,
            double paymentSuccessRatePct,
            long totalPayments,
            long completedRefundCount,
            List<TopProductMetric> topSellingProducts,
            List<WarehousePerformanceMetric> warehousePerformance,
            List<MonthlyTrendPoint> monthlyRevenueTrends
    ) {
    }

    public record ForecastBucketDto(
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal predictedQuantity,
            BigDecimal lowerBound,
            BigDecimal upperBound
    ) {
        public static ForecastBucketDto from(DemandForecast df) {
            return new ForecastBucketDto(
                    df.getPeriodStart(), df.getPeriodEnd(),
                    df.getPredictedQuantity(), df.getLowerBound(), df.getUpperBound());
        }
    }

    public record ForecastSummaryResponse(
            Long modelVersionId,
            Long productId,
            String sku,
            String modelName,
            String modelVersion,
            String baselineName,
            int trainObservations,
            int testObservations,
            BigDecimal baselineMae,
            BigDecimal selectedMae,
            BigDecimal wape,
            boolean sufficientData,
            String confidenceLevel,
            String notes,
            Instant createdAt,
            List<ForecastBucketDto> predictions
    ) {
        public static ForecastSummaryResponse from(
                ForecastModelVersion mv, String sku, List<DemandForecast> rows) {
            return new ForecastSummaryResponse(
                    mv.getId(), mv.getProductId(), sku, mv.getModelName(), mv.getModelVersion(),
                    mv.getBaselineName(), mv.getTrainObservations(), mv.getTestObservations(),
                    mv.getBaselineMae(), mv.getSelectedMae(), mv.getWape(),
                    mv.isSufficientData(), mv.getConfidenceLevel(), mv.getNotes(), mv.getCreatedAt(),
                    rows.stream().map(ForecastBucketDto::from).toList());
        }
    }

    public record InventoryRecommendationResponse(
            Long id,
            Long warehouseId,
            String warehouseCode,
            Long productId,
            String sku,
            String recommendationType,
            BigDecimal avgDailyDemand,
            BigDecimal estimatedDaysToDepletion,
            LocalDate estimatedDepletionDate,
            int suggestedSafetyStock,
            int suggestedReorderPoint,
            int recommendedReorderQty,
            String confidence,
            String reason,
            String status,
            Instant createdAt
    ) {
        public static InventoryRecommendationResponse from(InventoryRecommendation r) {
            return new InventoryRecommendationResponse(
                    r.getId(), r.getWarehouseId(), r.getWarehouseCode(), r.getProductId(), r.getSku(),
                    r.getRecommendationType(), r.getAvgDailyDemand(), r.getEstimatedDaysToDepletion(),
                    r.getEstimatedDepletionDate(), r.getSuggestedSafetyStock(),
                    r.getSuggestedReorderPoint(), r.getRecommendedReorderQty(),
                    r.getConfidence(), r.getReason(), r.getStatus(), r.getCreatedAt());
        }
    }

    public record AnomalyRecordResponse(
            Long id,
            String sourceType,
            Long sourceId,
            String anomalyType,
            String severity,
            BigDecimal score,
            String reason,
            String status,
            String reviewNotes,
            Instant reviewedAt,
            Instant createdAt
    ) {
        public static AnomalyRecordResponse from(AnomalyRecord a) {
            return new AnomalyRecordResponse(
                    a.getId(), a.getSourceType(), a.getSourceId(), a.getAnomalyType(),
                    a.getSeverity(), a.getScore(), a.getReason(), a.getStatus(),
                    a.getReviewNotes(), a.getReviewedAt(), a.getCreatedAt());
        }
    }

    public record AnalyticsJobResponse(
            Long id,
            String jobType,
            String status,
            String summaryJson,
            String errorMessage,
            Instant startedAt,
            Instant completedAt
    ) {
        public static AnalyticsJobResponse from(AnalyticsJob j) {
            return new AnalyticsJobResponse(
                    j.getId(), j.getJobType(), j.getStatus(), j.getSummaryJson(),
                    j.getErrorMessage(), j.getStartedAt(), j.getCompletedAt());
        }
    }

    public record ReportExportResponse(
            Long id,
            String reportType,
            String exportFormat,
            String filename,
            int rowCount,
            Instant createdAt
    ) {
        public static ReportExportResponse from(ReportExport e) {
            return new ReportExportResponse(
                    e.getId(), e.getReportType(), e.getExportFormat(),
                    e.getFilename(), e.getRowCount(), e.getCreatedAt());
        }
    }

    // Internal wire DTOs matching Python FastAPI schemas
    public record PythonSalesPoint(LocalDate sale_date, double quantity_sold, double revenue) {}
    public record PythonForecastRequest(long organization_id, long product_id, String sku,
                                        int horizon_days, String frequency, List<PythonSalesPoint> history) {}
    public record PythonForecastBucket(LocalDate period_start, LocalDate period_end,
                                       BigDecimal predicted_quantity, BigDecimal lower_bound, BigDecimal upper_bound) {}
    public record PythonModelEval(String model_name, String model_version, boolean sufficient_data,
                                  int train_observations, int test_observations, String baseline_name,
                                  BigDecimal baseline_mae, BigDecimal selected_mae, BigDecimal wape,
                                  String confidence_level, String notes) {}
    public record PythonForecastResponse(long organization_id, long product_id, String sku,
                                         String frequency, int horizon_days,
                                         PythonModelEval evaluation, List<PythonForecastBucket> predictions) {}

    public record PythonStockSnapshot(long warehouse_id, String warehouse_code, long product_id, String sku,
                                      int available_stock, int reserved_stock, int reorder_level,
                                      List<Double> daily_sales_last_30d) {}
    public record PythonInventoryRequest(long organization_id, int lead_time_days, double service_level_z,
                                         List<PythonStockSnapshot> items) {}
    public record PythonInventoryRecItem(long warehouse_id, String warehouse_code, long product_id, String sku,
                                         String recommendation_type, BigDecimal avg_daily_demand,
                                         BigDecimal estimated_days_to_depletion, LocalDate estimated_depletion_date,
                                         int suggested_safety_stock, int suggested_reorder_point,
                                         int recommended_reorder_qty, String confidence, String reason) {}
    public record PythonInventoryResponse(long organization_id, List<PythonInventoryRecItem> recommendations) {}

    public record PythonPaymentSample(long payment_id, Long order_id, Long customer_id,
                                      double amount, String currency, String status,
                                      String gateway_txn_id, Instant created_at) {}
    public record PythonReconSample(long record_id, String external_txn_id, String match_status,
                                    double external_amount, Double internal_amount, String discrepancy_type) {}
    public record PythonAnomalyRequest(long organization_id, List<PythonPaymentSample> transactions,
                                       List<PythonReconSample> reconciliation_records) {}
    public record PythonFlaggedAnomaly(String source_type, long source_id, String anomaly_type,
                                       String severity, BigDecimal score, String reason) {}
    public record PythonAnomalyResponse(long organization_id, int analyzed_payments,
                                        int analyzed_reconciliations, List<PythonFlaggedAnomaly> anomalies) {}
}
