package com.flowops360.modules.analytics.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.AnalyticsJobResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.AnomalyRecordResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ForecastSummaryResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.InventoryRecommendationResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonAnomalyRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonAnomalyResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonFlaggedAnomaly;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonForecastBucket;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonForecastRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonForecastResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonInventoryRecItem;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonInventoryRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonInventoryResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonModelEval;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonPaymentSample;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonReconSample;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonSalesPoint;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonStockSnapshot;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.TriggerForecastRequest;
import com.flowops360.modules.analytics.domain.AnalyticsJob;
import com.flowops360.modules.analytics.domain.AnomalyRecord;
import com.flowops360.modules.analytics.domain.DemandForecast;
import com.flowops360.modules.analytics.domain.ForecastModelVersion;
import com.flowops360.modules.analytics.domain.InventoryRecommendation;
import com.flowops360.modules.analytics.infrastructure.AnalyticsGatewayClient;
import com.flowops360.modules.analytics.infrastructure.AnalyticsJobRepository;
import com.flowops360.modules.analytics.infrastructure.AnomalyRecordRepository;
import com.flowops360.modules.analytics.infrastructure.DemandForecastRepository;
import com.flowops360.modules.analytics.infrastructure.ForecastModelVersionRepository;
import com.flowops360.modules.analytics.infrastructure.InventoryRecommendationRepository;
import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.inventory.domain.Inventory;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.InventoryRepository;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.domain.OrderStatus;
import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.reconciliation.domain.ReconciliationRecord;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AiIntelligenceService {

    @PersistenceContext
    private EntityManager em;

    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryRepository inventoryRepository;
    private final ForecastModelVersionRepository modelVersionRepository;
    private final DemandForecastRepository forecastRepository;
    private final InventoryRecommendationRepository recommendationRepository;
    private final AnomalyRecordRepository anomalyRepository;
    private final AnalyticsJobRepository jobRepository;
    private final AnalyticsGatewayClient gatewayClient;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AiIntelligenceService(
            ProductRepository productRepository,
            WarehouseRepository warehouseRepository,
            InventoryRepository inventoryRepository,
            ForecastModelVersionRepository modelVersionRepository,
            DemandForecastRepository forecastRepository,
            InventoryRecommendationRepository recommendationRepository,
            AnomalyRecordRepository anomalyRepository,
            AnalyticsJobRepository jobRepository,
            AnalyticsGatewayClient gatewayClient,
            SubscriptionService subscriptionService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
        this.inventoryRepository = inventoryRepository;
        this.modelVersionRepository = modelVersionRepository;
        this.forecastRepository = forecastRepository;
        this.recommendationRepository = recommendationRepository;
        this.anomalyRepository = anomalyRepository;
        this.jobRepository = jobRepository;
        this.gatewayClient = gatewayClient;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public ForecastSummaryResponse runDemandForecast(Long orgId, TriggerForecastRequest request) {
        subscriptionService.requireFeature(orgId, "ANALYTICS_AI");
        subscriptionService.trackAiCall(orgId);

        Product product = productRepository.findByIdAndOrganizationId(request.productId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", request.productId()));

        int horizon = request.horizonDays() != null ? request.horizonDays() : 30;
        String freq = request.frequency() != null && !request.frequency().isBlank()
                ? request.frequency().trim().toUpperCase() : "WEEKLY";

        AnalyticsJob job = jobRepository.save(new AnalyticsJob(orgId, "DEMAND_FORECAST", TenantContext.getUserId()));
        try {
            List<PythonSalesPoint> history = collectProductDailySales(orgId, product.getId());
            PythonForecastResponse pyRes = gatewayClient.requestForecast(new PythonForecastRequest(
                    orgId, product.getId(), product.getSku(), horizon, freq, history));

            PythonModelEval ev = pyRes.evaluation();
            ForecastModelVersion mv = modelVersionRepository.save(new ForecastModelVersion(
                    orgId, product.getId(), ev.model_name(), ev.model_version(), ev.baseline_name(),
                    ev.train_observations(), ev.test_observations(), ev.baseline_mae(),
                    ev.selected_mae(), ev.wape(), ev.sufficient_data(), ev.confidence_level(), ev.notes()));

            List<DemandForecast> rows = new ArrayList<>();
            for (PythonForecastBucket bucket : pyRes.predictions()) {
                rows.add(forecastRepository.save(new DemandForecast(
                        orgId, mv.getId(), product.getId(), product.getSku(), pyRes.frequency(),
                        pyRes.horizon_days(), bucket.period_start(), bucket.period_end(),
                        bucket.predicted_quantity(), bucket.lower_bound(), bucket.upper_bound())));
            }

            job.markCompleted(safeJson(Map.of(
                    "modelVersionId", mv.getId(), "modelName", mv.getModelName(),
                    "buckets", rows.size(), "confidence", mv.getConfidenceLevel())));
            jobRepository.save(job);
            auditService.record("AI_FORECAST_GENERATED", "FORECAST_MODEL_VERSION", mv.getId(), null,
                    Map.of("sku", product.getSku(), "modelName", mv.getModelName()));

            return ForecastSummaryResponse.from(mv, product.getSku(), rows);
        } catch (BusinessException ex) {
            job.markFailed(ex.getMessage());
            jobRepository.save(job);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<ForecastSummaryResponse> listLatestForecasts(Long orgId) {
        List<ForecastModelVersion> versions = modelVersionRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId);
        Map<Long, Product> prodMap = new HashMap<>();
        productRepository.findByOrganizationId(orgId).forEach(p -> prodMap.put(p.getId(), p));

        Map<Long, ForecastModelVersion> latestPerProd = new LinkedHashMap<>();
        for (ForecastModelVersion mv : versions) {
            latestPerProd.putIfAbsent(mv.getProductId(), mv);
        }
        return latestPerProd.values().stream().map(mv -> {
            String sku = prodMap.containsKey(mv.getProductId()) ? prodMap.get(mv.getProductId()).getSku() : "SKU-" + mv.getProductId();
            List<DemandForecast> buckets = forecastRepository
                    .findByOrganizationIdAndModelVersionIdOrderByPeriodStartAsc(orgId, mv.getId());
            return ForecastSummaryResponse.from(mv, sku, buckets);
        }).toList();
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public List<InventoryRecommendationResponse> generateInventoryIntelligence(Long orgId, Integer leadTimeDays) {
        subscriptionService.requireFeature(orgId, "ANALYTICS_AI");
        subscriptionService.trackAiCall(orgId);

        int lead = leadTimeDays != null ? leadTimeDays : 7;
        AnalyticsJob job = jobRepository.save(new AnalyticsJob(orgId, "INVENTORY_INTELLIGENCE", TenantContext.getUserId()));

        try {
            Map<Long, Warehouse> whMap = new HashMap<>();
            warehouseRepository.findByOrganizationIdAndActiveTrueOrderByFulfillmentPriorityAsc(orgId)
                    .forEach(w -> whMap.put(w.getId(), w));
            Map<Long, Product> prodMap = new HashMap<>();
            productRepository.findByOrganizationId(orgId).forEach(p -> prodMap.put(p.getId(), p));

            Map<String, List<Double>> sales30dByWhProd = collectLast30DaysSalesByWhAndProduct(orgId);
            List<Inventory> invList = inventoryRepository.findAllByOrganizationId(orgId);
            List<PythonStockSnapshot> snapshots = new ArrayList<>();
            for (Inventory inv : invList) {
                Warehouse wh = whMap.get(inv.getWarehouseId());
                Product p = prodMap.get(inv.getProductId());
                if (wh == null || p == null) {
                    continue;
                }
                int reorderLvl = inv.getReorderLevelOverride() != null ? inv.getReorderLevelOverride() : p.getReorderLevel();
                List<Double> series = sales30dByWhProd.getOrDefault(
                        inv.getWarehouseId() + ":" + inv.getProductId(), Collections.nCopies(30, 0.0));
                snapshots.add(new PythonStockSnapshot(
                        wh.getId(), wh.getCode(), p.getId(), p.getSku(),
                        inv.getAvailableQuantity(), inv.getReservedQuantity(), reorderLvl, series));
            }

            if (snapshots.isEmpty()) {
                job.markCompleted(safeJson(Map.of("recommendations", 0)));
                jobRepository.save(job);
                return List.of();
            }

            PythonInventoryResponse pyRes = gatewayClient.requestInventoryRecommendations(
                    new PythonInventoryRequest(orgId, lead, 1.65, snapshots));

            List<InventoryRecommendationResponse> saved = new ArrayList<>();
            for (PythonInventoryRecItem item : pyRes.recommendations()) {
                InventoryRecommendation entity = recommendationRepository.save(new InventoryRecommendation(
                        orgId, item.warehouse_id(), item.warehouse_code(), item.product_id(), item.sku(),
                        item.recommendation_type(), item.avg_daily_demand(),
                        item.estimated_days_to_depletion(), item.estimated_depletion_date(),
                        item.suggested_safety_stock(), item.suggested_reorder_point(),
                        item.recommended_reorder_qty(), item.confidence(), item.reason()));
                saved.add(InventoryRecommendationResponse.from(entity));
            }

            job.markCompleted(safeJson(Map.of("recommendations", saved.size())));
            jobRepository.save(job);
            return saved;
        } catch (BusinessException ex) {
            job.markFailed(ex.getMessage());
            jobRepository.save(job);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryRecommendationResponse> listRecommendations(Long orgId, String status, Pageable pageable) {
        Page<InventoryRecommendation> page = (status != null && !status.isBlank())
                ? recommendationRepository.findByOrganizationIdAndStatusOrderByCreatedAtDescIdDesc(
                        orgId, status.trim().toUpperCase(), pageable)
                : recommendationRepository.findByOrganizationIdOrderByCreatedAtDescIdDesc(orgId, pageable);
        return PageResponse.from(page.map(InventoryRecommendationResponse::from));
    }

    @Transactional
    public InventoryRecommendationResponse reviewRecommendation(Long orgId, Long id, String status) {
        InventoryRecommendation rec = recommendationRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("InventoryRecommendation", id));
        String normalized = status.trim().toUpperCase();
        if (!normalized.equals("ACKNOWLEDGED") && !normalized.equals("DISMISSED") && !normalized.equals("PO_REQUESTED")) {
            throw new BusinessException("Status must be ACKNOWLEDGED, DISMISSED, or PO_REQUESTED");
        }
        rec.markReviewed(normalized, TenantContext.getUserId());
        InventoryRecommendation saved = recommendationRepository.save(rec);
        auditService.record("INVENTORY_RECOMMENDATION_REVIEWED", "INVENTORY_RECOMMENDATION", saved.getId(),
                null, Map.of("status", normalized, "sku", saved.getSku()));
        return InventoryRecommendationResponse.from(saved);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public List<AnomalyRecordResponse> scanPaymentAnomalies(Long orgId) {
        subscriptionService.requireFeature(orgId, "ANALYTICS_AI");
        subscriptionService.trackAiCall(orgId);

        AnalyticsJob job = jobRepository.save(new AnalyticsJob(orgId, "ANOMALY_SCAN", TenantContext.getUserId()));
        try {
            List<Order> orders = em.createQuery("SELECT o FROM Order o WHERE o.organizationId = :orgId", Order.class)
                    .setParameter("orgId", orgId).getResultList();
            Map<Long, Long> orderToCustomer = new HashMap<>();
            orders.forEach(o -> orderToCustomer.put(o.getId(), o.getCustomerId()));

            List<Payment> payments = em.createQuery("SELECT p FROM Payment p WHERE p.organizationId = :orgId", Payment.class)
                    .setParameter("orgId", orgId).getResultList();
            List<PythonPaymentSample> txnSamples = payments.stream()
                    .map(p -> new PythonPaymentSample(
                            p.getId(),
                            p.getOrderId(),
                            orderToCustomer.get(p.getOrderId()),
                            p.getRequestedAmount().doubleValue(),
                            p.getCurrency(),
                            p.getStatus().name(),
                            p.getGatewayTxnId(),
                            p.getCreatedAt()))
                    .toList();

            List<ReconciliationRecord> recons = em.createQuery(
                    "SELECT r FROM ReconciliationRecord r WHERE r.organizationId = :orgId AND r.matchStatus <> 'MATCHED' AND r.matchStatus <> 'RESOLVED'",
                    ReconciliationRecord.class)
                    .setParameter("orgId", orgId).getResultList();
            List<PythonReconSample> reconSamples = recons.stream()
                    .map(r -> new PythonReconSample(
                            r.getId(),
                            r.getExternalTxnId(),
                            r.getMatchStatus().name(),
                            r.getExternalAmount().doubleValue(),
                            r.getInternalAmount() != null ? r.getInternalAmount().doubleValue() : null,
                            r.getDiscrepancyType()))
                    .toList();

            PythonAnomalyResponse pyRes = gatewayClient.requestAnomalyDetection(
                    new PythonAnomalyRequest(orgId, txnSamples, reconSamples));

            List<AnomalyRecordResponse> results = new ArrayList<>();
            for (PythonFlaggedAnomaly a : pyRes.anomalies()) {
                AnomalyRecord saved = anomalyRepository.save(new AnomalyRecord(
                        orgId, a.source_type(), a.source_id(), a.anomaly_type(),
                        a.severity(), a.score(), a.reason()));
                results.add(AnomalyRecordResponse.from(saved));
            }
            job.markCompleted(safeJson(Map.of("anomaliesDetected", results.size())));
            jobRepository.save(job);
            return results;
        } catch (BusinessException ex) {
            job.markFailed(ex.getMessage());
            jobRepository.save(job);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<AnomalyRecordResponse> listAnomalies(Long orgId, String status, Pageable pageable) {
        Page<AnomalyRecord> page = (status != null && !status.isBlank())
                ? anomalyRepository.findByOrganizationIdAndStatusOrderByCreatedAtDescIdDesc(
                        orgId, status.trim().toUpperCase(), pageable)
                : anomalyRepository.findByOrganizationIdOrderByCreatedAtDescIdDesc(orgId, pageable);
        return PageResponse.from(page.map(AnomalyRecordResponse::from));
    }

    @Transactional
    public AnomalyRecordResponse reviewAnomaly(Long orgId, Long id, String status, String notes) {
        AnomalyRecord anomaly = anomalyRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("AnomalyRecord", id));
        String normalized = status.trim().toUpperCase();
        if (!normalized.equals("REVIEWED_FALSE_POSITIVE") && !normalized.equals("CONFIRMED_ISSUE") && !normalized.equals("DISMISSED")) {
            throw new BusinessException("Status must be REVIEWED_FALSE_POSITIVE, CONFIRMED_ISSUE, or DISMISSED");
        }
        anomaly.resolve(normalized, TenantContext.getUserId(), notes);
        AnomalyRecord saved = anomalyRepository.save(anomaly);
        auditService.record("ANOMALY_REVIEWED", "ANOMALY_RECORD", saved.getId(), null,
                Map.of("status", normalized, "notes", notes != null ? notes : ""));
        return AnomalyRecordResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<AnalyticsJobResponse> listJobs(Long orgId, Pageable pageable) {
        return PageResponse.from(
                jobRepository.findByOrganizationIdOrderByStartedAtDescIdDesc(orgId, pageable)
                        .map(AnalyticsJobResponse::from));
    }

    private List<PythonSalesPoint> collectProductDailySales(Long orgId, Long productId) {
        List<Order> orders = em.createQuery("""
                SELECT DISTINCT o FROM Order o JOIN FETCH o.items i
                WHERE o.organizationId = :orgId AND i.productId = :prodId AND o.status <> :cancelled
                ORDER BY o.createdAt ASC
                """, Order.class)
                .setParameter("orgId", orgId)
                .setParameter("prodId", productId)
                .setParameter("cancelled", OrderStatus.CANCELLED)
                .getResultList();

        Map<LocalDate, double[]> daily = new LinkedHashMap<>();
        for (Order o : orders) {
            LocalDate d = o.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            for (OrderItem item : o.getItems()) {
                if (productId.equals(item.getProductId())) {
                    double[] vals = daily.computeIfAbsent(d, k -> new double[2]);
                    vals[0] += item.getQuantity();
                    vals[1] += item.getLineTotal().doubleValue();
                }
            }
        }
        return daily.entrySet().stream()
                .map(e -> new PythonSalesPoint(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    private Map<String, List<Double>> collectLast30DaysSalesByWhAndProduct(Long orgId) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant since = today.minusDays(29).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<Order> recent = em.createQuery("""
                SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items
                WHERE o.organizationId = :orgId AND o.createdAt >= :since AND o.status <> :cancelled
                """, Order.class)
                .setParameter("orgId", orgId)
                .setParameter("since", since)
                .setParameter("cancelled", OrderStatus.CANCELLED)
                .getResultList();

        Map<String, double[]> buckets = new HashMap<>();
        for (Order o : recent) {
            LocalDate d = o.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            int dayOffset = (int) ChronoUnit.DAYS.between(today.minusDays(29), d);
            if (dayOffset < 0 || dayOffset >= 30) {
                continue;
            }
            for (OrderItem i : o.getItems()) {
                String key = i.getWarehouseId() + ":" + i.getProductId();
                double[] arr = buckets.computeIfAbsent(key, k -> new double[30]);
                arr[dayOffset] += i.getQuantity();
            }
        }

        Map<String, List<Double>> out = new HashMap<>();
        buckets.forEach((k, arr) -> {
            List<Double> list = new ArrayList<>(30);
            for (double v : arr) {
                list.add(v);
            }
            out.put(k, list);
        });
        return out;
    }

    private String safeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
