package com.flowops360.modules.inventory.api;

import com.flowops360.modules.inventory.application.InventoryService;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InboundStockRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.InventoryResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.LowStockAlertResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.RejectAdjustmentRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockAdjustmentRequest;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockAdjustmentResponse;
import com.flowops360.modules.inventory.application.dto.InventoryDtos.StockTransferRequest;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory", description = "Multi-warehouse stock tracking, adjustments, transfers & alerts")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY:READ')")
    @Operation(summary = "Search paginated inventory across warehouses")
    public ApiResponse<PageResponse<InventoryResponse>> search(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "false") boolean lowStockOnly,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(inventoryService.searchInventory(
                requireOrgId(), warehouseId, productId, lowStockOnly, search,
                PageRequest.of(Math.max(page, 0), boundedSize, Sort.by("id").descending())));
    }

    @GetMapping("/warehouses/{warehouseId}/products/{productId}")
    @PreAuthorize("hasAuthority('INVENTORY:READ')")
    @Operation(summary = "Get stock details for a specific warehouse and product")
    public ApiResponse<InventoryResponse> getStockDetails(
            @PathVariable Long warehouseId,
            @PathVariable Long productId) {
        return ApiResponse.ok(inventoryService.getStockDetails(requireOrgId(), warehouseId, productId));
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasAuthority('INVENTORY:READ')")
    @Operation(summary = "Get low-stock alerts across all warehouses")
    public ApiResponse<List<LowStockAlertResponse>> getLowStockAlerts() {
        return ApiResponse.ok(inventoryService.getLowStockAlerts(requireOrgId()));
    }

    @PostMapping("/inbound")
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST')")
    @Operation(summary = "Receive inbound stock into a warehouse")
    public ResponseEntity<ApiResponse<InventoryResponse>> receiveInbound(
            @Valid @RequestBody InboundStockRequest request) {
        InventoryResponse response = inventoryService.receiveInboundStock(requireOrgId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Inbound stock recorded", response));
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAuthority('INVENTORY:ADJUST')")
    @Operation(summary = "Request a stock adjustment (sellable delta, mark damaged, or write off damaged)")
    public ResponseEntity<ApiResponse<StockAdjustmentResponse>> requestAdjustment(
            @Valid @RequestBody StockAdjustmentRequest request) {
        StockAdjustmentResponse response = inventoryService.requestAdjustment(requireOrgId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Stock adjustment recorded", response));
    }

    @GetMapping("/adjustments")
    @PreAuthorize("hasAuthority('INVENTORY:READ')")
    @Operation(summary = "List stock adjustments")
    public ApiResponse<PageResponse<StockAdjustmentResponse>> listAdjustments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(inventoryService.listAdjustments(
                requireOrgId(), PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @PostMapping("/adjustments/{adjustmentId}/approve")
    @PreAuthorize("hasAuthority('INVENTORY:APPROVE_ADJUSTMENT')")
    @Operation(summary = "Approve a pending stock adjustment")
    public ApiResponse<StockAdjustmentResponse> approveAdjustment(@PathVariable Long adjustmentId) {
        return ApiResponse.ok("Stock adjustment approved",
                inventoryService.approveAdjustment(requireOrgId(), adjustmentId));
    }

    @PostMapping("/adjustments/{adjustmentId}/reject")
    @PreAuthorize("hasAuthority('INVENTORY:APPROVE_ADJUSTMENT')")
    @Operation(summary = "Reject a pending stock adjustment")
    public ApiResponse<StockAdjustmentResponse> rejectAdjustment(
            @PathVariable Long adjustmentId,
            @Valid @RequestBody RejectAdjustmentRequest request) {
        return ApiResponse.ok("Stock adjustment rejected",
                inventoryService.rejectAdjustment(requireOrgId(), adjustmentId, request.notes()));
    }

    @PostMapping("/transfer")
    @PreAuthorize("hasAuthority('INVENTORY:TRANSFER')")
    @Operation(summary = "Transfer stock atomically between two warehouses")
    public ApiResponse<List<InventoryResponse>> transferStock(@Valid @RequestBody StockTransferRequest request) {
        return ApiResponse.ok("Stock transferred", inventoryService.transferStock(requireOrgId(), request));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
