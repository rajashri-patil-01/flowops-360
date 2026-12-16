package com.flowops360.modules.inventory.application.dto;

import com.flowops360.modules.inventory.domain.Warehouse;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class WarehouseDtos {

    private WarehouseDtos() {
    }

    public record CreateWarehouseRequest(
            @NotBlank @Size(max = 48) String code,
            @NotBlank @Size(max = 150) String name,
            String addressJson,
            @Min(1) Integer fulfillmentPriority
    ) {
    }

    public record UpdateWarehouseRequest(
            @NotBlank @Size(max = 150) String name,
            String addressJson,
            @Min(1) Integer fulfillmentPriority,
            Boolean active
    ) {
    }

    public record WarehouseResponse(
            Long id,
            Long organizationId,
            String code,
            String name,
            String addressJson,
            int fulfillmentPriority,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static WarehouseResponse from(Warehouse w) {
            return new WarehouseResponse(
                    w.getId(),
                    w.getOrganizationId(),
                    w.getCode(),
                    w.getName(),
                    w.getAddressJson(),
                    w.getFulfillmentPriority(),
                    w.isActive(),
                    w.getCreatedAt(),
                    w.getUpdatedAt()
            );
        }
    }
}
