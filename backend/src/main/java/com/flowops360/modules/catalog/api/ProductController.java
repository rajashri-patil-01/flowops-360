package com.flowops360.modules.catalog.api;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.domain.ProductPriceHistory;
import com.flowops360.modules.catalog.infrastructure.ProductPriceHistoryRepository;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.inventory.infrastructure.InventoryRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Product catalog, SKU management, bulk import & pricing history")
public class ProductController {

    private final ProductRepository productRepository;
    private final ProductPriceHistoryRepository priceHistoryRepository;
    private final InventoryRepository inventoryRepository;
    private final AuditService auditService;

    public ProductController(
            ProductRepository productRepository,
            ProductPriceHistoryRepository priceHistoryRepository,
            InventoryRepository inventoryRepository,
            AuditService auditService
    ) {
        this.productRepository = productRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.inventoryRepository = inventoryRepository;
        this.auditService = auditService;
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 64) String sku,
            @NotBlank @Size(max = 200) String name,
            Long categoryId,
            @Size(max = 1000) String description,
            @NotNull @DecimalMin("0.00") BigDecimal costPrice,
            @NotNull @DecimalMin("0.00") BigDecimal sellingPrice,
            @DecimalMin("0.00") BigDecimal taxRate,
            @Size(max = 24) String unitOfMeasure,
            @Min(0) Integer reorderLevel,
            @Size(max = 500) String imageUrl
    ) {
        public CreateProductRequest(String sku, String name, Long categoryId, String description,
                                    BigDecimal costPrice, BigDecimal sellingPrice, BigDecimal taxRate,
                                    String unitOfMeasure, Integer reorderLevel) {
            this(sku, name, categoryId, description, costPrice, sellingPrice, taxRate, unitOfMeasure, reorderLevel, null);
        }
    }

    public record UpdateProductRequest(
            @NotBlank @Size(max = 200) String name,
            Long categoryId,
            @Size(max = 1000) String description,
            @NotNull @DecimalMin("0.00") BigDecimal costPrice,
            @NotNull @DecimalMin("0.00") BigDecimal sellingPrice,
            @DecimalMin("0.00") BigDecimal taxRate,
            @Size(max = 24) String unitOfMeasure,
            @Min(0) Integer reorderLevel,
            Boolean active,
            @Size(max = 500) String imageUrl
    ) {
        public UpdateProductRequest(String name, Long categoryId, String description,
                                    BigDecimal costPrice, BigDecimal sellingPrice, BigDecimal taxRate,
                                    String unitOfMeasure, Integer reorderLevel, Boolean active) {
            this(name, categoryId, description, costPrice, sellingPrice, taxRate, unitOfMeasure, reorderLevel, active, null);
        }
    }

    public record BulkImportRequest(@NotEmpty @Valid List<CreateProductRequest> items) {}

    public record BulkImportResult(int createdCount, int skippedCount, List<String> skippedSkus) {}

    public record PriceHistoryResponse(
            Long id, BigDecimal oldCostPrice, BigDecimal newCostPrice,
            BigDecimal oldSellingPrice, BigDecimal newSellingPrice,
            Long changedBy, String reason, Instant createdAt) {
        static PriceHistoryResponse from(ProductPriceHistory h) {
            return new PriceHistoryResponse(
                    h.getId(), h.getOldCostPrice(), h.getNewCostPrice(),
                    h.getOldSellingPrice(), h.getNewSellingPrice(),
                    h.getChangedBy(), h.getReason(), h.getCreatedAt());
        }
    }

    public record ProductResponse(
            Long id, Long categoryId, String sku, String name, String description,
            BigDecimal costPrice, BigDecimal sellingPrice, BigDecimal taxRate,
            String unitOfMeasure, int reorderLevel, boolean active,
            String imageUrl, long onHandQuantity, long availableQuantity, Instant createdAt) {
        static ProductResponse from(Product p, long onHand, long available) {
            return new ProductResponse(
                    p.getId(), p.getCategoryId(), p.getSku(), p.getName(),
                    p.getDescription(), p.getCostPrice(), p.getSellingPrice(), p.getTaxRate(),
                    p.getUnitOfMeasure(), p.getReorderLevel(), p.isActive(),
                    p.getImageUrl(), onHand, available, p.getCreatedAt());
        }
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Create a product SKU")
    public ResponseEntity<ApiResponse<ProductResponse>> create(@Valid @RequestBody CreateProductRequest req) {
        Long orgId = requireOrgId();
        String sku = req.sku().trim().toUpperCase();
        if (productRepository.findByOrganizationIdAndSku(orgId, sku).isPresent()) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        int reorder = req.reorderLevel() != null ? req.reorderLevel() : 10;
        Product product = new Product(orgId, sku, req.name().trim(), req.costPrice(), req.sellingPrice(), req.taxRate(), reorder);
        product.updateDetails(req.categoryId(), req.name().trim(), req.description(), req.costPrice(),
                req.sellingPrice(), req.taxRate(), req.unitOfMeasure(), reorder, true);
        product.setImageUrl(normalizeUrl(req.imageUrl()));
        Product saved = productRepository.save(product);

        priceHistoryRepository.save(new ProductPriceHistory(
                orgId, saved.getId(), null, saved.getCostPrice(),
                null, saved.getSellingPrice(), TenantContext.getUserId(), "Initial SKU catalog entry"));
        auditService.record("PRODUCT_CREATED", "PRODUCT", saved.getId(), null,
                Map.of("sku", saved.getSku(), "sellingPrice", saved.getSellingPrice()));

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Product created", ProductResponse.from(saved, 0L, 0L)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Update product SKU details")
    public ApiResponse<ProductResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateProductRequest req) {
        Long orgId = requireOrgId();
        Product product = productRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        BigDecimal oldCost = product.getCostPrice();
        BigDecimal oldSell = product.getSellingPrice();

        int reorder = req.reorderLevel() != null ? req.reorderLevel() : product.getReorderLevel();
        boolean active = req.active() != null ? req.active() : product.isActive();
        product.updateDetails(req.categoryId(), req.name().trim(), req.description(),
                req.costPrice(), req.sellingPrice(), req.taxRate(), req.unitOfMeasure(), reorder, active);
        if (req.imageUrl() != null) {
            product.setImageUrl(normalizeUrl(req.imageUrl()));
        }
        Product saved = productRepository.save(product);

        if (oldCost.compareTo(saved.getCostPrice()) != 0 || oldSell.compareTo(saved.getSellingPrice()) != 0) {
            priceHistoryRepository.save(new ProductPriceHistory(
                    orgId, saved.getId(), oldCost, saved.getCostPrice(),
                    oldSell, saved.getSellingPrice(), TenantContext.getUserId(), "Catalog price update"));
        }
        auditService.record("PRODUCT_UPDATED", "PRODUCT", saved.getId(), null,
                Map.of("sku", saved.getSku(), "active", saved.isActive()));

        long[] stock = loadStockForProduct(orgId, saved.getId());
        return ApiResponse.ok("Product updated", ProductResponse.from(saved, stock[0], stock[1]));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Deactivate (archive) a product SKU safely")
    public ApiResponse<ProductResponse> deactivate(@PathVariable Long id) {
        Long orgId = requireOrgId();
        Product product = productRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        product.updateDetails(product.getCategoryId(), product.getName(), product.getDescription(),
                product.getCostPrice(), product.getSellingPrice(), product.getTaxRate(),
                product.getUnitOfMeasure(), product.getReorderLevel(), false);
        Product saved = productRepository.save(product);
        auditService.record("PRODUCT_DEACTIVATED", "PRODUCT", saved.getId(), null, Map.of("sku", saved.getSku()));
        long[] stock = loadStockForProduct(orgId, saved.getId());
        return ApiResponse.ok("Product deactivated", ProductResponse.from(saved, stock[0], stock[1]));
    }

    @PostMapping("/bulk-import")
    @PreAuthorize("hasAuthority('PRODUCT:WRITE')")
    @Transactional
    @Operation(summary = "Bulk import product SKUs (skips duplicate SKUs safely)")
    public ApiResponse<BulkImportResult> bulkImport(@Valid @RequestBody BulkImportRequest request) {
        Long orgId = requireOrgId();
        int created = 0;
        List<String> skipped = new ArrayList<>();
        for (CreateProductRequest req : request.items()) {
            String sku = req.sku().trim().toUpperCase();
            if (productRepository.findByOrganizationIdAndSku(orgId, sku).isPresent()) {
                skipped.add(sku);
                continue;
            }
            int reorder = req.reorderLevel() != null ? req.reorderLevel() : 10;
            Product product = new Product(orgId, sku, req.name().trim(),
                    req.costPrice(), req.sellingPrice(), req.taxRate(), reorder);
            product.updateDetails(req.categoryId(), req.name().trim(), req.description(),
                    req.costPrice(), req.sellingPrice(), req.taxRate(), req.unitOfMeasure(), reorder, true);
            product.setImageUrl(normalizeUrl(req.imageUrl()));
            Product saved = productRepository.save(product);
            priceHistoryRepository.save(new ProductPriceHistory(
                    orgId, saved.getId(), null, saved.getCostPrice(),
                    null, saved.getSellingPrice(), TenantContext.getUserId(), "Bulk SKU import"));
            created++;
        }
        auditService.record("PRODUCTS_BULK_IMPORTED", "PRODUCT", orgId, null,
                Map.of("created", created, "skipped", skipped.size()));
        return ApiResponse.ok("Bulk import finished", new BulkImportResult(created, skipped.size(), skipped));
    }

    @GetMapping("/{id}/price-history")
    @PreAuthorize("hasAuthority('PRODUCT:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Get product pricing revision timeline")
    public ApiResponse<List<PriceHistoryResponse>> priceHistory(@PathVariable Long id) {
        Long orgId = requireOrgId();
        productRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        return ApiResponse.ok(priceHistoryRepository
                .findByOrganizationIdAndProductIdOrderByCreatedAtDescIdDesc(orgId, id)
                .stream().map(PriceHistoryResponse::from).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCT:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Get product SKU details")
    public ApiResponse<ProductResponse> get(@PathVariable Long id) {
        Long orgId = requireOrgId();
        Product product = productRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        long[] stock = loadStockForProduct(orgId, product.getId());
        return ApiResponse.ok(ProductResponse.from(product, stock[0], stock[1]));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCT:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Search and sort organization products")
    public ApiResponse<PageResponse<ProductResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) String statusFilter,
            @RequestParam(required = false) String stockStatus,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long orgId = requireOrgId();
        String safeSort = switch (sortBy) {
            case "sku", "sellingPrice", "costPrice", "reorderLevel", "createdAt" -> sortBy;
            default -> "name";
        };
        Sort sort = "desc".equalsIgnoreCase(sortDir)
                ? Sort.by(safeSort).descending() : Sort.by(safeSort).ascending();

        String resolvedStatus = resolveStatusFilter(statusFilter, activeOnly);
        String normSku = (sku != null && !sku.isBlank()) ? sku.trim() : null;
        String normStock = (stockStatus != null && !stockStatus.isBlank() && !"ALL".equalsIgnoreCase(stockStatus))
                ? stockStatus.trim().toUpperCase() : null;
        String normSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        Page<Product> productPage = productRepository.searchProductsAdvanced(
                orgId, resolvedStatus, categoryId, normSku, normStock, normSearch,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort));

        Map<Long, long[]> stockMap = loadStockMap(orgId, productPage.getContent());
        return ApiResponse.ok(PageResponse.from(productPage.map(p -> {
            long[] s = stockMap.getOrDefault(p.getId(), new long[]{0L, 0L});
            return ProductResponse.from(p, s[0], s[1]);
        })));
    }

    private String resolveStatusFilter(String statusFilter, Boolean activeOnly) {
        if (statusFilter != null && !statusFilter.isBlank()) {
            return switch (statusFilter.trim().toUpperCase()) {
                case "ALL" -> "ALL";
                case "INACTIVE" -> "INACTIVE";
                default -> "ACTIVE";
            };
        }
        if (activeOnly != null && !activeOnly) {
            return "ALL";
        }
        return "ACTIVE";
    }

    private long[] loadStockForProduct(Long orgId, Long productId) {
        List<Object[]> rows = inventoryRepository.sumStockByProductIds(orgId, List.of(productId));
        if (rows.isEmpty()) {
            return new long[]{0L, 0L};
        }
        long onHand = ((Number) rows.get(0)[1]).longValue();
        long reserved = ((Number) rows.get(0)[2]).longValue();
        return new long[]{onHand, Math.max(0L, onHand - reserved)};
    }

    private Map<Long, long[]> loadStockMap(Long orgId, List<Product> products) {
        if (products.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = products.stream().map(Product::getId).toList();
        Map<Long, long[]> map = new HashMap<>();
        for (Object[] row : inventoryRepository.sumStockByProductIds(orgId, ids)) {
            long pid = ((Number) row[0]).longValue();
            long onHand = ((Number) row[1]).longValue();
            long reserved = ((Number) row[2]).longValue();
            map.put(pid, new long[]{onHand, Math.max(0L, onHand - reserved)});
        }
        return map;
    }

    private String normalizeUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("/")) {
            return trimmed;
        }
        return null;
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
