package com.flowops360.shared.infrastructure.web;

import com.flowops360.modules.analytics.infrastructure.AnomalyRecordRepository;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.inventory.infrastructure.InventoryRepository;
import com.flowops360.modules.invoice.infrastructure.InvoiceRepository;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.infrastructure.audit.AuditLogRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/workspace")
@Tag(name = "Workspace", description = "Global search & real-time operational notifications")
public class WorkspaceController {

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final InvoiceRepository invoiceRepository;
    private final InventoryRepository inventoryRepository;
    private final AnomalyRecordRepository anomalyRepository;
    private final AuditLogRepository auditLogRepository;

    public WorkspaceController(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            InvoiceRepository invoiceRepository,
            InventoryRepository inventoryRepository,
            AnomalyRecordRepository anomalyRepository,
            AuditLogRepository auditLogRepository
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.invoiceRepository = invoiceRepository;
        this.inventoryRepository = inventoryRepository;
        this.anomalyRepository = anomalyRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public record SearchHit(String type, String title, String subtitle, String route) {}
    public record WorkspaceNotification(String id, String severity, String title, String detail, String route, Instant timestamp) {}

    @GetMapping("/search")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    @Operation(summary = "Tenant-scoped global search across products, orders & invoices")
    public ApiResponse<List<SearchHit>> search(@RequestParam String q) {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null || q == null || q.trim().length() < 2) {
            return ApiResponse.ok(List.of());
        }
        String term = q.trim();
        List<SearchHit> hits = new ArrayList<>();

        productRepository.searchProducts(orgId, true, null, term, PageRequest.of(0, 4))
                .forEach(p -> hits.add(new SearchHit(
                        "PRODUCT", p.getSku() + " — " + p.getName(),
                        "Unit price " + p.getSellingPrice(), "/products/" + p.getId())));

        orderRepository.searchOrders(orgId, null, null, term, PageRequest.of(0, 4))
                .forEach(o -> hits.add(new SearchHit(
                        "ORDER", o.getOrderNumber(),
                        o.getStatus() + " • " + o.getCurrency() + " " + o.getTotalAmount(), "/orders/" + o.getId())));

        invoiceRepository.search(orgId, null, term, PageRequest.of(0, 4))
                .forEach(inv -> hits.add(new SearchHit(
                        "INVOICE", inv.getInvoiceNumber(),
                        inv.getStatus() + " • " + inv.getCurrency() + " " + inv.getTotalAmount(), "/invoices/" + inv.getId())));

        return ApiResponse.ok(hits);
    }

    @GetMapping("/notifications")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    @Operation(summary = "Live tenant notifications for low-stock alerts, anomalies & recent activity")
    public ApiResponse<List<WorkspaceNotification>> notifications() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            return ApiResponse.ok(List.of());
        }
        List<WorkspaceNotification> items = new ArrayList<>();

        inventoryRepository.findLowStockItems(orgId).stream().limit(4).forEach(inv ->
                items.add(new WorkspaceNotification(
                        "low-" + inv.getId(), "WARNING",
                        "Low Stock Alert (Warehouse #" + inv.getWarehouseId() + ")",
                        "Product #" + inv.getProductId() + " has " + inv.getAvailableQuantity() + " units available",
                        "/inventory/" + inv.getWarehouseId() + "/" + inv.getProductId(),
                        inv.getUpdatedAt() != null ? inv.getUpdatedAt() : Instant.now())));

        anomalyRepository.findByOrganizationIdAndStatusOrderByCreatedAtDescIdDesc(
                orgId, "PENDING_REVIEW", PageRequest.of(0, 4)).forEach(anom ->
                items.add(new WorkspaceNotification(
                        "anom-" + anom.getId(), "CRITICAL",
                        anom.getAnomalyType() + " Signal",
                        anom.getReason(),
                        "/ai-intelligence",
                        anom.getCreatedAt())));

        auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId, PageRequest.of(0, 5)).forEach(log ->
                items.add(new WorkspaceNotification(
                        "audit-" + log.getId(), "INFO",
                        log.getAction().replace('_', ' '),
                        log.getEntityType() + " #" + log.getEntityId(),
                        "/orders",
                        log.getCreatedAt())));

        return ApiResponse.ok(items);
    }
}
