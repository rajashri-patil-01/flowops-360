package com.flowops360.modules.inventory.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "warehouses")
public class Warehouse extends BaseTenantEntity {

    @Column(name = "code", nullable = false, length = 48)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "address", columnDefinition = "json")
    private String addressJson;

    @Column(name = "fulfillment_priority", nullable = false)
    private int fulfillmentPriority = 100;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected Warehouse() {
    }

    public Warehouse(Long organizationId, String code, String name, String addressJson, int fulfillmentPriority) {
        setOrganizationId(organizationId);
        this.code = code;
        this.name = name;
        this.addressJson = addressJson;
        this.fulfillmentPriority = fulfillmentPriority;
        this.active = true;
    }

    public void updateDetails(String name, String addressJson, int fulfillmentPriority, boolean active) {
        this.name = name;
        this.addressJson = addressJson;
        this.fulfillmentPriority = fulfillmentPriority;
        this.active = active;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getAddressJson() { return addressJson; }
    public int getFulfillmentPriority() { return fulfillmentPriority; }
    public boolean isActive() { return active; }
}
