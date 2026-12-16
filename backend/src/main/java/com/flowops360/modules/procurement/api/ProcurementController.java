package com.flowops360.modules.procurement.api;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.procurement.domain.PurchaseOrder;
import com.flowops360.modules.procurement.domain.Supplier;
import com.flowops360.modules.procurement.infrastructure.PurchaseOrderRepository;
import com.flowops360.modules.procurement.infrastructure.SupplierRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/procurement/orders")
@Tag(name = "Procurement", description = "Supplier purchase orders and warehouse inbound receiving")
public class ProcurementController {

    private final PurchaseOrderRepository poRepository;
    private final SupplierRepository supplierRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public ProcurementController(
            PurchaseOrderRepository poRepository,
            SupplierRepository supplierRepository,
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            InventoryService inventoryService,
            AuditService auditService
    ) {
        this.poRepository = poRepository;
        this.supplierRepository = supplierRepository;
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    public record CreatePurchaseOrderRequest(
            @NotNull Long supplierId,
            @NotNull Long warehouseId,
            @NotNull Long productId,
            @Min(1) int quantity,
            @DecimalMin("0.00") BigDecimal unitCost,
            LocalDate expectedDate,
            @Size(max = 500) String notes
    ) {
    }

    public record PurchaseOrderResponse(
            Long id, String poNumber, Long supplierId, String supplierName,
            Long warehouseId, String warehouseName, Long productId, String productSku,
            String productName, int quantity, BigDecimal unitCost, BigDecimal totalCost,
            String status, LocalDate expectedDate, Instant receivedAt, String notes, Instant createdAt) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "List organization procurement purchase orders")
    public ApiResponse<PageResponse<PurchaseOrderResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long orgId = requireOrgId();
        Page<PurchaseOrder> poPage = poRepository.findByOrganizationIdOrderByCreatedAtDescIdDesc(
                orgId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return ApiResponse.ok(PageResponse.from(poPage.map(po -> toResponse(orgId, po))));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST') or hasAuthority('WAREHOUSE:WRITE')")
    @Transactional
    @Operation(summary = "Create purchase order for warehouse replenishment")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> create(@Valid @RequestBody CreatePurchaseOrderRequest req) {
        Long orgId = requireOrgId();
        Supplier supplier = supplierRepository.findByIdAndOrganizationId(req.supplierId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", req.supplierId()));
        if (!"ACTIVE".equalsIgnoreCase(supplier.getStatus())) {
            throw new BusinessException("Supplier is inactive: " + supplier.getCode());
        }
        Warehouse warehouse = warehouseRepository.findByIdAndOrganizationId(req.warehouseId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", req.warehouseId()));
        if (!warehouse.isActive()) {
            throw new BusinessException("Warehouse is inactive: " + warehouse.getCode());
        }
        Product product = productRepository.findByIdAndOrganizationId(req.productId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", req.productId()));
        if (!product.isActive()) {
            throw new BusinessException("Product is inactive: " + product.getSku());
        }

        BigDecimal unitCost = req.unitCost() != null ? req.unitCost() : product.getCostPrice();
        LocalDate expected = req.expectedDate() != null
                ? req.expectedDate()
                : LocalDate.now().plusDays(Math.max(supplier.getLeadTimeDays(), 1));
        String poNumber = "PO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        PurchaseOrder saved = poRepository.save(new PurchaseOrder(
                orgId, poNumber, req.supplierId(), req.warehouseId(), req.productId(),
                req.quantity(), unitCost, expected, req.notes()));
        auditService.record("PURCHASE_ORDER_CREATED", "PURCHASE_ORDER", saved.getId(), null,
                Map.of("poNumber", poNumber, "quantity", req.quantity(), "productId", req.productId()));

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Purchase order created", toResponse(orgId, saved)));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST') or hasAuthority('WAREHOUSE:WRITE')")
    @Transactional
    @Operation(summary = "Mark purchase order received and add inbound stock to target warehouse")
    public ApiResponse<PurchaseOrderResponse> receive(@PathVariable Long id) {
        Long orgId = requireOrgId();
        PurchaseOrder po = poRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));
        if (!"ORDERED".equals(po.getStatus())) {
            throw new BusinessException("Only ORDERED purchase orders can be received");
        }
        po.markReceived();
        PurchaseOrder saved = poRepository.save(po);

        inventoryService.receiveInboundStock(orgId, new InboundStockRequest(
                po.getWarehouseId(), po.getProductId(), po.getQuantity(),
                null, "Procurement receipt (" + po.getPoNumber() + ")"));
        auditService.record("PURCHASE_ORDER_RECEIVED", "PURCHASE_ORDER", saved.getId(), null,
                Map.of("poNumber", po.getPoNumber(), "quantity", po.getQuantity()));

        return ApiResponse.ok("Purchase order received into inventory", toResponse(orgId, saved));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST') or hasAuthority('WAREHOUSE:WRITE')")
    @Transactional
    @Operation(summary = "Cancel an open purchase order")
    public ApiResponse<PurchaseOrderResponse> cancel(@PathVariable Long id) {
        Long orgId = requireOrgId();
        PurchaseOrder po = poRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));
        if (!"ORDERED".equals(po.getStatus())) {
            throw new BusinessException("Only ORDERED purchase orders can be cancelled");
        }
        po.markCancelled();
        return ApiResponse.ok("Purchase order cancelled", toResponse(orgId, poRepository.save(po)));
    }

    private PurchaseOrderResponse toResponse(Long orgId, PurchaseOrder po) {
        Supplier supplier = supplierRepository.findByIdAndOrganizationId(po.getSupplierId(), orgId).orElse(null);
        Warehouse wh = warehouseRepository.findByIdAndOrganizationId(po.getWarehouseId(), orgId).orElse(null);
        Product prod = productRepository.findByIdAndOrganizationId(po.getProductId(), orgId).orElse(null);
        return new PurchaseOrderResponse(
                po.getId(), po.getPoNumber(), po.getSupplierId(),
                supplier != null ? supplier.getName() : "Supplier #" + po.getSupplierId(),
                po.getWarehouseId(),
                wh != null ? wh.getName() : "Warehouse #" + po.getWarehouseId(),
                po.getProductId(),
                prod != null ? prod.getSku() : "SKU",
                prod != null ? prod.getName() : "Product #" + po.getProductId(),
                po.getQuantity(), po.getUnitCost(), po.getTotalCost(),
                po.getStatus(), po.getExpectedDate(), po.getReceivedAt(),
                po.getNotes(), po.getCreatedAt()
        );
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
