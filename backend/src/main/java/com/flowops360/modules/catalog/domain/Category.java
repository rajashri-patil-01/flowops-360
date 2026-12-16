package com.flowops360.modules.catalog.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category extends BaseTenantEntity {

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "slug", nullable = false, length = 140)
    private String slug;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected Category() {
    }

    public Category(Long organizationId, String name, String slug) {
        setOrganizationId(organizationId);
        this.name = name;
        this.slug = slug;
        this.active = true;
    }

    public void updateDetails(String name, String description, Long parentId, boolean active) {
        this.name = name;
        this.description = description;
        this.parentId = parentId;
        this.active = active;
    }

    public Long getParentId() { return parentId; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
}
