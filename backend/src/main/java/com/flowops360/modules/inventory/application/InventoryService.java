package com.flowops360.modules.inventory.application;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.AdjustmentMode;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InventoryResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.LowStockAlertResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.ReservationItemRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockAdjustmentRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockAdjustmentResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockMovementResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockReservationResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockTransferRequest;
import com.flowops360.modules.inventory.domain.Inventory;
import com.flowops360.modules.inventory.domain.MovementType;
import com.flowops360.modules.inventory.domain.ReservationStatus;
import com.flowops360.modules.inventory.domain.StockAdjustment;
import com.flowops360.modules.inventory.domain.StockMovement;
import com.flowops360.modules.inventory.domain.StockReservation;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.InventoryRepository;
import com.flowops360.modules.inventory.infrastructure.StockAdjustmentRepository;
import com.flowops360.modules.inventory.infrastructure.StockMovementRepository;
import com.flowops360.modules.inventory.infrastructure.StockReservationRepository;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final StockReservationRepository stockReservationRepository;
    private final StockAdjustmentRepository stockAdjustmentRepository;
    private final AuditService auditService;
    private final OutboxService outboxService;

    public InventoryService(
            InventoryRepository inventoryRepository,
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            StockMovementRepository stockMovementRepository,
            StockReservationRepository stockReservationRepository,
            StockAdjustmentRepository stockAdjustmentRepository,
            AuditService auditService,
            OutboxService outboxService
    ) {
        this.inventoryRepository = inventoryRepository;
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.stockReservationRepository = stockReservationRepository;
        this.stockAdjustmentRepository = stockAdjustmentRepository;
        this.auditService = auditService;
        this.outboxService = outboxService;
    }

    @Transactional
    public InventoryResponse receiveInboundStock(Long orgId, InboundStockRequest request) {
        Warehouse warehouse = requireActiveWarehouse(orgId, request.warehouseId());
        Product product = requireProduct(orgId, request.productId());

        Inventory inventory = lockOrCreateInventory(orgId, warehouse.getId(), product.getId(), request.reorderLevelOverride());
        if (request.reorderLevelOverride() != null) {
            inventory.setReorderLevelOverride(request.reorderLevelOverride());
        }
        inventory.adjustSellable(request.quantity());
        Inventory saved = inventoryRepository.save(inventory);

        String reason = (request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Inbound stock receipt";
        recordMovement(orgId, warehouse.getId(), product.getId(), MovementType.INBOUND,
                request.quantity(), saved.getAvailableQuantity(), "INBOUND", saved.getId(), reason);
        auditService.record("INVENTORY_INBOUND", "INVENTORY", saved.getId(), null,
                Map.of("warehouseId", warehouse.getId(), "productId", product.getId(),
                        "added", request.quantity(), "totalStock", saved.getOnHandQuantity()));

        return toInventoryResponse(saved, warehouse, product);
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> searchInventory(
            Long orgId, Long warehouseId, Long productId, boolean lowStockOnly, String search, Pageable pageable) {
        String normalizedSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<Inventory> page = inventoryRepository.searchInventory(
                orgId, warehouseId, productId, lowStockOnly, normalizedSearch, pageable);

        Map<Long, Warehouse> warehouses = loadWarehouses(page.getContent().stream().map(Inventory::getWarehouseId).collect(Collectors.toSet()));
        Map<Long, Product> products = loadProducts(orgId, page.getContent().stream().map(Inventory::getProductId).collect(Collectors.toSet()));

        return PageResponse.from(page.map(inv -> toInventoryResponse(
                inv, warehouses.get(inv.getWarehouseId()), products.get(inv.getProductId()))));
    }

    @Transactional(readOnly = true)
    public InventoryResponse getStockDetails(Long orgId, Long warehouseId, Long productId) {
        Warehouse warehouse = requireWarehouse(orgId, warehouseId);
        Product product = requireProduct(orgId, productId);
        Inventory inventory = inventoryRepository
                .findByOrganizationIdAndWarehouseIdAndProductId(orgId, warehouseId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory", warehouseId + ":" + productId));
        return toInventoryResponse(inventory, warehouse, product);
    }

    @Transactional(readOnly = true)
    public List<LowStockAlertResponse> getLowStockAlerts(Long orgId) {
        List<Inventory> items = inventoryRepository.findLowStockItems(orgId);
        if (items.isEmpty()) {
            return List.of();
        }
        Map<Long, Warehouse> warehouses = loadWarehouses(items.stream().map(Inventory::getWarehouseId).collect(Collectors.toSet()));
        Map<Long, Product> products = loadProducts(orgId, items.stream().map(Inventory::getProductId).collect(Collectors.toSet()));

        return items.stream().map(inv -> {
            Warehouse w = warehouses.get(inv.getWarehouseId());
            Product p = products.get(inv.getProductId());
            int effectiveReorder = inv.getReorderLevelOverride() != null
                    ? inv.getReorderLevelOverride() : p.getReorderLevel();
            return new LowStockAlertResponse(
                    inv.getId(), inv.getWarehouseId(), w.getCode(), inv.getProductId(),
                    p.getSku(), p.getName(), inv.getAvailableQuantity(), effectiveReorder);
        }).toList();
    }

    @Transactional
    public StockAdjustmentResponse requestAdjustment(Long orgId, StockAdjustmentRequest request) {
        requireWarehouse(orgId, request.warehouseId());
        requireProduct(orgId, request.productId());
        if (request.quantityDelta() == 0) {
            throw new BusinessException("Adjustment quantityDelta cannot be zero");
        }
        if (request.mode() != AdjustmentMode.SELLABLE_DELTA && request.quantityDelta() <= 0) {
            throw new BusinessException("Damaged stock adjustment quantity must be positive");
        }

        Long actorId = TenantContext.getUserId() != null ? TenantContext.getUserId() : 0L;
        String encodedReason = request.mode().name() + ":" + request.reasonCode().trim().toUpperCase();
        StockAdjustment adjustment = new StockAdjustment(
                orgId, request.warehouseId(), request.productId(), request.quantityDelta(),
                encodedReason, request.notes(), actorId);
        StockAdjustment saved = stockAdjustmentRepository.save(adjustment);

        if (request.autoApprove()) {
            return approveAdjustment(orgId, saved.getId());
        }
        auditService.record("STOCK_ADJUSTMENT_REQUESTED", "STOCK_ADJUSTMENT", saved.getId(), null,
                Map.of("warehouseId", request.warehouseId(), "productId", request.productId(),
                        "delta", request.quantityDelta(), "mode", request.mode().name()));
        return StockAdjustmentResponse.from(saved);
    }

    @Transactional
    public StockAdjustmentResponse approveAdjustment(Long orgId, Long adjustmentId) {
        StockAdjustment adjustment = stockAdjustmentRepository.findByIdAndOrganizationId(adjustmentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("StockAdjustment", adjustmentId));
        if (!"PENDING_APPROVAL".equals(adjustment.getStatus())) {
            throw new BusinessException("Stock adjustment is already in status: " + adjustment.getStatus());
        }

        Product product = requireProduct(orgId, adjustment.getProductId());
        Inventory inventory = lockOrCreateInventory(orgId, adjustment.getWarehouseId(), adjustment.getProductId(), null);

        AdjustmentMode mode = parseAdjustmentMode(adjustment.getReasonCode());
        MovementType movementType;
        int delta = adjustment.getQuantityDelta();

        switch (mode) {
            case MARK_DAMAGED -> {
                inventory.moveSellableToDamaged(delta);
                movementType = MovementType.DAMAGE_QUARANTINE;
                delta = -delta;
            }
            case WRITE_OFF_DAMAGED -> {
                inventory.adjustDamaged(-delta);
                movementType = MovementType.DAMAGE_WRITE_OFF;
                delta = -delta;
            }
            case SELLABLE_DELTA -> {
                inventory.adjustSellable(delta);
                movementType = MovementType.ADJUSTMENT;
            }
            default -> throw new BusinessException("Unsupported adjustment mode");
        }

        Inventory savedInv = inventoryRepository.save(inventory);
        Long approverId = TenantContext.getUserId() != null ? TenantContext.getUserId() : 0L;
        adjustment.approve(approverId);
        StockAdjustment savedAdj = stockAdjustmentRepository.save(adjustment);

        recordMovement(orgId, adjustment.getWarehouseId(), adjustment.getProductId(), movementType,
                delta, savedInv.getAvailableQuantity(), "STOCK_ADJUSTMENT", savedAdj.getId(), adjustment.getNotes());
        checkAndPublishLowStock(orgId, savedInv, product);
        auditService.record("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", savedAdj.getId(), null,
                Map.of("status", "APPROVED", "availableAfter", savedInv.getAvailableQuantity(),
                        "damagedAfter", savedInv.getDamagedQuantity()));

        return StockAdjustmentResponse.from(savedAdj);
    }

    @Transactional
    public StockAdjustmentResponse rejectAdjustment(Long orgId, Long adjustmentId, String notes) {
        StockAdjustment adjustment = stockAdjustmentRepository.findByIdAndOrganizationId(adjustmentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("StockAdjustment", adjustmentId));
        if (!"PENDING_APPROVAL".equals(adjustment.getStatus())) {
            throw new BusinessException("Stock adjustment is already in status: " + adjustment.getStatus());
        }
        Long approverId = TenantContext.getUserId() != null ? TenantContext.getUserId() : 0L;
        adjustment.reject(approverId, notes);
        StockAdjustment saved = stockAdjustmentRepository.save(adjustment);
        auditService.record("STOCK_ADJUSTMENT_REJECTED", "STOCK_ADJUSTMENT", saved.getId(), null,
                Map.of("status", "REJECTED", "notes", saved.getNotes() != null ? saved.getNotes() : ""));
        return StockAdjustmentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockAdjustmentResponse> listAdjustments(Long orgId, Pageable pageable) {
        return PageResponse.from(stockAdjustmentRepository
                .findByOrganizationIdOrderByCreatedAtDesc(orgId, pageable)
                .map(StockAdjustmentResponse::from));
    }

    /**
     * Transfers stock atomically between two warehouses using deterministic lock ordering
     * (lower warehouseId locked before higher warehouseId) to eliminate deadlocks.
     */
    @Transactional
    public List<InventoryResponse> transferStock(Long orgId, StockTransferRequest request) {
        if (request.sourceWarehouseId().equals(request.targetWarehouseId())) {
            throw new BusinessException("Source and target warehouses must be different");
        }
        Warehouse sourceWh = requireActiveWarehouse(orgId, request.sourceWarehouseId());
        Warehouse targetWh = requireActiveWarehouse(orgId, request.targetWarehouseId());
        Product product = requireProduct(orgId, request.productId());

        // Lock in ascending warehouseId order to prevent circular lock wait deadlocks.
        Inventory sourceInv;
        Inventory targetInv;
        if (sourceWh.getId() < targetWh.getId()) {
            sourceInv = lockExistingInventory(orgId, sourceWh.getId(), product.getId());
            targetInv = lockOrCreateInventory(orgId, targetWh.getId(), product.getId(), null);
        } else {
            targetInv = lockOrCreateInventory(orgId, targetWh.getId(), product.getId(), null);
            sourceInv = lockExistingInventory(orgId, sourceWh.getId(), product.getId());
        }

        if (sourceInv.getAvailableQuantity() < request.quantity()) {
            throw new com.flowops360.shared.exception.InsufficientStockException(
                    product.getId(), sourceWh.getId(), request.quantity(), sourceInv.getAvailableQuantity());
        }

        sourceInv.adjustSellable(-request.quantity());
        targetInv.adjustSellable(request.quantity());

        Inventory savedSource = inventoryRepository.save(sourceInv);
        Inventory savedTarget = inventoryRepository.save(targetInv);

        String reason = (request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Transfer " + sourceWh.getCode() + " -> " + targetWh.getCode();
        recordMovement(orgId, sourceWh.getId(), product.getId(), MovementType.TRANSFER_OUT,
                -request.quantity(), savedSource.getAvailableQuantity(), "TRANSFER", targetWh.getId(), reason);
        recordMovement(orgId, targetWh.getId(), product.getId(), MovementType.TRANSFER_IN,
                request.quantity(), savedTarget.getAvailableQuantity(), "TRANSFER", sourceWh.getId(), reason);

        checkAndPublishLowStock(orgId, savedSource, product);
        auditService.record("STOCK_TRANSFERRED", "INVENTORY", product.getId(), null,
                Map.of("fromWarehouseId", sourceWh.getId(), "toWarehouseId", targetWh.getId(),
                        "quantity", request.quantity()));

        return List.of(
                toInventoryResponse(savedSource, sourceWh, product),
                toInventoryResponse(savedTarget, targetWh, product)
        );
    }

    /**
     * Atomically reserves inventory for all order lines inside a single transaction.
     * Sorts lock targets deterministically by (warehouseId, productId) to avoid deadlocks.
     */
    @Transactional
    public List<StockReservationResponse> reserveStockForOrder(
            Long orgId, Long orderId, List<ReservationItemRequest> items, int ttlMinutes) {
        List<ReservationItemRequest> ordered = items.stream()
                .sorted(Comparator.comparing(ReservationItemRequest::warehouseId)
                        .thenComparing(ReservationItemRequest::productId))
                .toList();

        Instant expiresAt = Instant.now().plus(Duration.ofMinutes(ttlMinutes));
        List<StockReservation> created = new ArrayList<>(ordered.size());

        for (ReservationItemRequest req : ordered) {
            Product product = requireProduct(orgId, req.productId());
            Inventory inventory = lockExistingInventory(orgId, req.warehouseId(), req.productId());
            inventory.reserve(req.quantity());
            Inventory savedInv = inventoryRepository.save(inventory);

            Long orderItemId = req.orderItemId() != null ? req.orderItemId() : 0L;
            StockReservation reservation = new StockReservation(
                    orgId, orderId, orderItemId, req.warehouseId(), req.productId(), req.quantity(), expiresAt);
            created.add(stockReservationRepository.save(reservation));

            recordMovement(orgId, req.warehouseId(), req.productId(), MovementType.RESERVE,
                    -req.quantity(), savedInv.getAvailableQuantity(), "ORDER", orderId,
                    "Reserved for order #" + orderId);
            checkAndPublishLowStock(orgId, savedInv, product);
        }

        outboxService.publish(orgId, "ORDER", orderId, "StockReserved", "inventory.stock_reserved",
                Map.of("orderId", orderId, "reservationsCount", created.size(), "expiresAt", expiresAt.toString()));

        return created.stream().map(StockReservationResponse::from).toList();
    }

    /**
     * Releases all ACTIVE/COMMITTED reservations for an order (cancellation or expiration).
     */
    @Transactional
    public void releaseReservationsForOrder(Long orgId, Long orderId, ReservationStatus targetStatus, String reason) {
        List<StockReservation> reservations = stockReservationRepository
                .findByOrganizationIdAndOrderIdOrderByWarehouseIdAscProductIdAsc(orgId, orderId);

        for (StockReservation res : reservations) {
            if (res.getStatus() != ReservationStatus.ACTIVE && res.getStatus() != ReservationStatus.COMMITTED) {
                continue;
            }
            if (res.getQuantity() <= 0) {
                continue;
            }
            Inventory inventory = lockExistingInventory(orgId, res.getWarehouseId(), res.getProductId());
            inventory.release(res.getQuantity());
            Inventory savedInv = inventoryRepository.save(inventory);

            if (targetStatus == ReservationStatus.EXPIRED) {
                res.markExpired();
            } else {
                res.markReleased();
            }
            stockReservationRepository.save(res);

            recordMovement(orgId, res.getWarehouseId(), res.getProductId(), MovementType.RELEASE,
                    res.getQuantity(), savedInv.getAvailableQuantity(), "ORDER", orderId, reason);
        }

        auditService.record("STOCK_RESERVATIONS_RELEASED", "ORDER", orderId, null,
                Map.of("targetStatus", targetStatus.name(), "reason", reason));
    }

    /**
     * Converts reserved stock into permanent fulfillment deduction during partial or full shipment.
     */
    @Transactional
    public void deductReservedStockForFulfillment(
            Long orgId, Long orderId, Long orderItemId, Long warehouseId, Long productId, int shippedQty) {
        Inventory inventory = lockExistingInventory(orgId, warehouseId, productId);
        inventory.deductReserved(shippedQty);
        Inventory savedInv = inventoryRepository.save(inventory);

        List<StockReservation> reservations = stockReservationRepository
                .findByOrganizationIdAndOrderIdOrderByWarehouseIdAscProductIdAsc(orgId, orderId);

        int remainingToDeduct = shippedQty;
        for (StockReservation res : reservations) {
            if (remainingToDeduct == 0) {
                break;
            }
            if ((res.getStatus() == ReservationStatus.ACTIVE || res.getStatus() == ReservationStatus.COMMITTED)
                    && res.getOrderItemId().equals(orderItemId)
                    && res.getQuantity() > 0) {
                int step = Math.min(remainingToDeduct, res.getQuantity());
                res.reduceQuantityForPartialFulfillment(step);
                stockReservationRepository.save(res);
                remainingToDeduct -= step;
            }
        }
        if (remainingToDeduct > 0) {
            throw new BusinessException("Active reservation mismatch for order item " + orderItemId);
        }

        recordMovement(orgId, warehouseId, productId, MovementType.DEDUCT,
                -shippedQty, savedInv.getAvailableQuantity(), "ORDER_FULFILLMENT", orderId,
                "Shipped " + shippedQty + " units for order #" + orderId);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockMovementResponse> searchMovements(
            Long orgId, Long warehouseId, Long productId, MovementType movementType, Pageable pageable) {
        Page<StockMovement> page = stockMovementRepository.searchMovements(
                orgId, warehouseId, productId, movementType, pageable);
        Map<Long, Warehouse> warehouses = loadWarehouses(page.getContent().stream().map(StockMovement::getWarehouseId).collect(Collectors.toSet()));
        Map<Long, Product> products = loadProducts(orgId, page.getContent().stream().map(StockMovement::getProductId).collect(Collectors.toSet()));

        return PageResponse.from(page.map(m -> {
            Warehouse w = warehouses.get(m.getWarehouseId());
            Product p = products.get(m.getProductId());
            return StockMovementResponse.from(
                    m,
                    w != null ? w.getCode() : "WH-" + m.getWarehouseId(),
                    p != null ? p.getSku() : "SKU-" + m.getProductId()
            );
        }));
    }

    @Transactional(readOnly = true)
    public List<StockReservationResponse> getOrderReservations(Long orgId, Long orderId) {
        return stockReservationRepository
                .findByOrganizationIdAndOrderIdOrderByWarehouseIdAscProductIdAsc(orgId, orderId)
                .stream()
                .map(StockReservationResponse::from)
                .toList();
    }

    private Inventory lockExistingInventory(Long orgId, Long warehouseId, Long productId) {
        return inventoryRepository.findForUpdate(orgId, warehouseId, productId)
                .orElseThrow(() -> new com.flowops360.shared.exception.InsufficientStockException(
                        productId, warehouseId, 1, 0));
    }

    private Inventory lockOrCreateInventory(Long orgId, Long warehouseId, Long productId, Integer reorderOverride) {
        return inventoryRepository.findForUpdate(orgId, warehouseId, productId)
                .orElseGet(() -> {
                    try {
                        return inventoryRepository.saveAndFlush(
                                new Inventory(orgId, warehouseId, productId, 0, reorderOverride));
                    } catch (DataIntegrityViolationException ex) {
                        return inventoryRepository.findForUpdate(orgId, warehouseId, productId)
                                .orElseThrow(() -> ex);
                    }
                });
    }

    private void recordMovement(Long orgId, Long warehouseId, Long productId, MovementType type,
                                int delta, int availableAfter, String refType, Long refId, String reason) {
        StockMovement movement = new StockMovement(
                orgId, warehouseId, productId, type, delta, availableAfter,
                refType, refId, reason, TenantContext.getUserId());
        stockMovementRepository.save(movement);
    }

    private void checkAndPublishLowStock(Long orgId, Inventory inv, Product product) {
        int threshold = inv.getReorderLevelOverride() != null
                ? inv.getReorderLevelOverride() : product.getReorderLevel();
        if (inv.getAvailableQuantity() <= threshold) {
            outboxService.publish(orgId, "INVENTORY", inv.getId(), "LowStockDetected", "inventory.low_stock",
                    Map.of("warehouseId", inv.getWarehouseId(), "productId", product.getId(),
                            "sku", product.getSku(), "availableStock", inv.getAvailableQuantity(),
                            "reorderLevel", threshold));
        }
    }

    private AdjustmentMode parseAdjustmentMode(String encodedReason) {
        int idx = encodedReason.indexOf(':');
        if (idx <= 0) {
            return AdjustmentMode.SELLABLE_DELTA;
        }
        return AdjustmentMode.valueOf(encodedReason.substring(0, idx));
    }

    private Warehouse requireWarehouse(Long orgId, Long warehouseId) {
        return warehouseRepository.findByIdAndOrganizationId(warehouseId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", warehouseId));
    }

    private Warehouse requireActiveWarehouse(Long orgId, Long warehouseId) {
        Warehouse w = requireWarehouse(orgId, warehouseId);
        if (!w.isActive()) {
            throw new BusinessException("Warehouse is inactive: " + w.getCode());
        }
        return w;
    }

    private Product requireProduct(Long orgId, Long productId) {
        return productRepository.findByIdAndOrganizationId(productId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", productId));
    }

    private Map<Long, Warehouse> loadWarehouses(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return warehouseRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity()));
    }

    private Map<Long, Product> loadProducts(Long orgId, Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return productRepository.findByOrganizationIdAndIdIn(orgId, ids).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
    }

    private InventoryResponse toInventoryResponse(Inventory inv, Warehouse warehouse, Product product) {
        int reorderLevel = inv.getReorderLevelOverride() != null
                ? inv.getReorderLevelOverride()
                : (product != null ? product.getReorderLevel() : 10);
        int available = inv.getAvailableQuantity();
        return new InventoryResponse(
                inv.getId(),
                inv.getWarehouseId(),
                warehouse != null ? warehouse.getCode() : "WH-" + inv.getWarehouseId(),
                warehouse != null ? warehouse.getName() : "",
                inv.getProductId(),
                product != null ? product.getSku() : "SKU-" + inv.getProductId(),
                product != null ? product.getName() : "",
                inv.getOnHandQuantity(),
                inv.getReservedQuantity(),
                available,
                inv.getDamagedQuantity(),
                reorderLevel,
                available <= reorderLevel,
                inv.getUpdatedAt()
        );
    }
}
