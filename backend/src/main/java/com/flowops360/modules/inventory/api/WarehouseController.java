package com.flowops360.modules.inventory.api;

import com.flowops360.modules.inventory.application.WarehouseService;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.UpdateWarehouseRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.WarehouseResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/warehouses")
@Tag(name = "Warehouses", description = "Multi-warehouse management endpoints")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('WAREHOUSE:WRITE')")
    @Operation(summary = "Create a new warehouse")
    public ResponseEntity<ApiResponse<WarehouseResponse>> create(@Valid @RequestBody CreateWarehouseRequest request) {
        WarehouseResponse created = warehouseService.create(requireOrgId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Warehouse created", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('WAREHOUSE:WRITE')")
    @Operation(summary = "Update warehouse details")
    public ApiResponse<WarehouseResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateWarehouseRequest request) {
        return ApiResponse.ok("Warehouse updated", warehouseService.update(requireOrgId(), id, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('WAREHOUSE:READ')")
    @Operation(summary = "Get warehouse by ID")
    public ApiResponse<WarehouseResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(warehouseService.getById(requireOrgId(), id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('WAREHOUSE:READ')")
    @Operation(summary = "Search and paginate warehouses")
    public ApiResponse<PageResponse<WarehouseResponse>> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(warehouseService.search(
                requireOrgId(),
                active,
                search,
                PageRequest.of(Math.max(page, 0), boundedSize, Sort.by("fulfillmentPriority").ascending())));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
