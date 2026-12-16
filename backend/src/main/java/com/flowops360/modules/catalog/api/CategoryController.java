package com.flowops360.modules.catalog.api;

import com.flowops360.modules.catalog.domain.Category;
import com.flowops360.modules.catalog.infrastructure.CategoryRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories", description = "Product category management endpoints")
public class CategoryController {

    private final CategoryRepository categoryRepository;

    public CategoryController(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public record UpsertCategoryRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            Long parentId,
            Boolean active
    ) {
    }

    public record CategoryResponse(Long id, Long parentId, String name, String slug, String description, boolean active) {
        static CategoryResponse from(Category c) {
            return new CategoryResponse(c.getId(), c.getParentId(), c.getName(), c.getSlug(), c.getDescription(), c.isActive());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCT:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "List organization categories")
    public ApiResponse<List<CategoryResponse>> list() {
        return ApiResponse.ok(categoryRepository.findByOrganizationIdOrderByNameAsc(requireOrgId())
                .stream().map(CategoryResponse::from).toList());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Create product category")
    public ResponseEntity<ApiResponse<CategoryResponse>> create(@Valid @RequestBody UpsertCategoryRequest req) {
        Long orgId = requireOrgId();
        String slug = req.name().trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        if (categoryRepository.findByOrganizationIdAndSlug(orgId, slug).isPresent()) {
            throw new ConflictException("Category slug already exists: " + slug);
        }
        Category cat = new Category(orgId, req.name().trim(), slug);
        cat.updateDetails(req.name().trim(), req.description(), req.parentId(), req.active() == null || req.active());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Category created", CategoryResponse.from(categoryRepository.save(cat))));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Update product category")
    public ApiResponse<CategoryResponse> update(@PathVariable Long id, @Valid @RequestBody UpsertCategoryRequest req) {
        Category cat = categoryRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
        cat.updateDetails(req.name().trim(), req.description(), req.parentId(),
                req.active() != null ? req.active() : cat.isActive());
        return ApiResponse.ok("Category updated", CategoryResponse.from(categoryRepository.save(cat)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Deactivate product category")
    public ApiResponse<CategoryResponse> deactivate(@PathVariable Long id) {
        Category cat = categoryRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
        cat.updateDetails(cat.getName(), cat.getDescription(), cat.getParentId(), false);
        return ApiResponse.ok("Category deactivated", CategoryResponse.from(categoryRepository.save(cat)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
