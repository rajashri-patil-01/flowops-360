package com.flowops360.shared.infrastructure.web;

import com.flowops360.modules.catalog.domain.Product;
import com.flowops360.modules.catalog.infrastructure.ProductRepository;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.inventory.domain.Inventory;
import com.flowops360.modules.inventory.domain.Warehouse;
import com.flowops360.modules.inventory.infrastructure.InventoryRepository;
import com.flowops360.modules.inventory.infrastructure.WarehouseRepository;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.modules.order.application.dto.OrderDtos.ReturnOrderRequest;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/portal")
@Tag(name = "Self-Service Portal", description = "Customer & staff unified storefront bootstrap, stock availability & return requests")
public class PortalController {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final OrderService orderService;
    private final AuditService auditService;

    public PortalController(
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            CustomerRepository customerRepository,
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            OrderService orderService,
            AuditService auditService
    ) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.orderService = orderService;
        this.auditService = auditService;
    }

    public record PortalOrgSummary(Long id, String code, String name, String baseCurrency, String timezone) {}
    public record PortalCustomerSummary(Long id, String customerCode, String fullName, String email, String companyName) {}
    public record PortalWarehouseOption(Long id, String code, String name) {}
    public record WarehouseStockEntry(Long warehouseId, String warehouseCode, String warehouseName, int availableQuantity) {}
    public record PortalProductItem(
            Long id,
            String sku,
            String name,
            Long categoryId,
            String description,
            BigDecimal sellingPrice,
            BigDecimal taxRate,
            String unitOfMeasure,
            String imageUrl,
            int totalAvailable,
            List<WarehouseStockEntry> warehouseStock
    ) {}

    public record PortalBootstrapResponse(
            PortalOrgSummary organization,
            PortalCustomerSummary selfCustomer,
            List<PortalWarehouseOption> warehouses,
            List<PortalProductItem> products
    ) {}

    @GetMapping("/bootstrap")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    @Operation(summary = "Load self-service storefront context, active warehouses, and live SKU availability")
    public ApiResponse<PortalBootstrapResponse> bootstrap() {
        Long orgId = requireOrgId();
        Long userId = TenantContext.getUserId();

        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", orgId));

        Customer selfCustomer = resolveOrProvisionSelfCustomer(orgId, userId);

        List<Warehouse> activeWarehouses = warehouseRepository
                .findByOrganizationIdAndActiveTrueOrderByFulfillmentPriorityAsc(orgId);
        Map<Long, Warehouse> whMap = new HashMap<>();
        List<PortalWarehouseOption> warehouseOptions = new ArrayList<>();
        for (Warehouse w : activeWarehouses) {
            whMap.put(w.getId(), w);
            warehouseOptions.add(new PortalWarehouseOption(w.getId(), w.getCode(), w.getName()));
        }

        List<Inventory> allInv = inventoryRepository.findAllByOrganizationId(orgId);
        Map<Long, List<WarehouseStockEntry>> stockByProduct = new HashMap<>();
        for (Inventory inv : allInv) {
            Warehouse w = whMap.get(inv.getWarehouseId());
            if (w == null || inv.getAvailableQuantity() <= 0) {
                continue;
            }
            stockByProduct
                    .computeIfAbsent(inv.getProductId(), k -> new ArrayList<>())
                    .add(new WarehouseStockEntry(w.getId(), w.getCode(), w.getName(), inv.getAvailableQuantity()));
        }

        List<Product> products = productRepository
                .findByOrganizationIdAndActiveTrue(orgId, PageRequest.of(0, 100))
                .getContent();
        List<PortalProductItem> productItems = products.stream()
                .map(p -> {
                    List<WarehouseStockEntry> whStock = stockByProduct.getOrDefault(p.getId(), List.of());
                    int totalAvail = whStock.stream().mapToInt(WarehouseStockEntry::availableQuantity).sum();
                    return new PortalProductItem(
                            p.getId(), p.getSku(), p.getName(), p.getCategoryId(), p.getDescription(),
                            p.getSellingPrice(), p.getTaxRate(), p.getUnitOfMeasure(), p.getImageUrl(),
                            totalAvail, whStock
                    );
                })
                .toList();

        return ApiResponse.ok(new PortalBootstrapResponse(
                new PortalOrgSummary(org.getId(), org.getCode(), org.getName(), org.getBaseCurrency(), org.getTimezone()),
                selfCustomer == null ? null : new PortalCustomerSummary(
                        selfCustomer.getId(), selfCustomer.getCustomerCode(),
                        selfCustomer.getFullName(), selfCustomer.getEmail(), selfCustomer.getCompanyName()),
                warehouseOptions,
                productItems
        ));
    }

    @PostMapping("/orders/{orderId}/request-return")
    @PreAuthorize("hasAuthority('RETURN:REQUEST') or hasAuthority('RETURN:APPROVE')")
    @Transactional
    @Operation(summary = "Submit a customer return request on a delivered order")
    public ApiResponse<OrderResponse> requestReturn(
            @PathVariable Long orderId,
            @Valid @RequestBody ReturnOrderRequest request) {
        Long orgId = requireOrgId();
        OrderResponse existing = orderService.getOrder(orgId, orderId);
        Long userId = TenantContext.getUserId();
        if (userId != null) {
            Customer self = customerRepository.findByOrganizationIdAndUserId(orgId, userId).orElse(null);
            if (self != null && !self.getId().equals(existing.customerId())) {
                // Only block if user is strictly linked to a different customer without staff approval role
                boolean isStaff = userRepository.findByIdAndOrganizationId(userId, orgId)
                        .map(u -> u.getRoles().stream().anyMatch(r -> !"CUSTOMER".equals(r.getName())))
                        .orElse(false);
                if (!isStaff) {
                    throw new BusinessException("Customers can only request returns for their own orders");
                }
            }
        }
        OrderResponse updated = orderService.markReturned(orgId, orderId, request.reason());
        auditService.record("PORTAL_RETURN_REQUESTED", "ORDER", orderId,
                Map.of("status", existing.status().name()),
                Map.of("status", updated.status().name(), "reason", request.reason()));
        return ApiResponse.ok("Return request recorded", updated);
    }

    private Customer resolveOrProvisionSelfCustomer(Long orgId, Long userId) {
        if (userId == null) {
            return null;
        }
        return customerRepository.findByOrganizationIdAndUserId(orgId, userId)
                .orElseGet(() -> {
                    User user = userRepository.findByIdAndOrganizationId(userId, orgId).orElse(null);
                    if (user == null) {
                        return null;
                    }
                    Customer byEmail = customerRepository
                            .findByOrganizationIdAndEmailIgnoreCase(orgId, user.getEmail())
                            .orElse(null);
                    if (byEmail != null) {
                        if (byEmail.getUserId() == null) {
                            byEmail.setUserId(userId);
                            return customerRepository.save(byEmail);
                        }
                        return byEmail;
                    }
                    Customer created = new Customer(
                            orgId,
                            "CUST-U" + userId,
                            user.getFullName(),
                            user.getEmail()
                    );
                    created.setUserId(userId);
                    return customerRepository.save(created);
                });
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
