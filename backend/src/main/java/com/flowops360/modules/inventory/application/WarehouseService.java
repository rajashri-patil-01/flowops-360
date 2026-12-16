package com.flowops360.modules.inventory.application;

import com.flowops360.modules.inventory.application.dto.WarehouseDtos.CreateWarehouseRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.UpdateWarehouseRequest;
import com.flowops360.modules.inventory.application.dto.WarehouseDtos.WarehouseResponse;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final AuditService auditService;
    private final SubscriptionService subscriptionService;

    public WarehouseService(
            WarehouseRepository warehouseRepository,
            AuditService auditService,
            SubscriptionService subscriptionService
    ) {
        this.warehouseRepository = warehouseRepository;
        this.auditService = auditService;
        this.subscriptionService = subscriptionService;
    }

    @Transactional
    public WarehouseResponse create(Long orgId, CreateWarehouseRequest request) {
        subscriptionService.enforceWarehouseQuota(orgId);
        String normalizedCode = request.code().trim().toUpperCase();
        if (warehouseRepository.findByOrganizationIdAndCode(orgId, normalizedCode).isPresent()) {
            throw new ConflictException("Warehouse code already exists: " + normalizedCode);
        }
        int priority = request.fulfillmentPriority() != null ? request.fulfillmentPriority() : 100;
        Warehouse warehouse = new Warehouse(orgId, normalizedCode, request.name().trim(),
                request.addressJson(), priority);
        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.record("WAREHOUSE_CREATED", "WAREHOUSE", saved.getId(), null,
                Map.of("code", saved.getCode(), "name", saved.getName()));
        return WarehouseResponse.from(saved);
    }

    @Transactional
    public WarehouseResponse update(Long orgId, Long warehouseId, UpdateWarehouseRequest request) {
        Warehouse warehouse = warehouseRepository.findByIdAndOrganizationId(warehouseId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", warehouseId));
        Map<String, Object> before = Map.of("name", warehouse.getName(), "active", warehouse.isActive());
        int priority = request.fulfillmentPriority() != null
                ? request.fulfillmentPriority() : warehouse.getFulfillmentPriority();
        boolean active = request.active() != null ? request.active() : warehouse.isActive();

        warehouse.updateDetails(request.name().trim(), request.addressJson(), priority, active);
        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.record("WAREHOUSE_UPDATED", "WAREHOUSE", saved.getId(), before,
                Map.of("name", saved.getName(), "active", saved.isActive()));
        return WarehouseResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getById(Long orgId, Long warehouseId) {
        Warehouse warehouse = warehouseRepository.findByIdAndOrganizationId(warehouseId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", warehouseId));
        return WarehouseResponse.from(warehouse);
    }

    @Transactional(readOnly = true)
    public PageResponse<WarehouseResponse> search(Long orgId, Boolean active, String search, Pageable pageable) {
        String normalizedSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<WarehouseResponse> page = warehouseRepository.search(orgId, active, normalizedSearch, pageable)
                .map(WarehouseResponse::from);
        return PageResponse.from(page);
    }
}
