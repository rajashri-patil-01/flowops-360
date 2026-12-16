package com.flowops360.modules.customer.api;

import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.order.application.OrderService;
import com.flowops360.modules.order.application.dto.OrderDtos.OrderResponse;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers", description = "Customer directory, CRUD & order history endpoints")
public class CustomerController {

    private final CustomerRepository customerRepository;
    private final OrderService orderService;

    public CustomerController(CustomerRepository customerRepository, OrderService orderService) {
        this.customerRepository = customerRepository;
        this.orderService = orderService;
    }

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 48) String customerCode,
            @NotBlank @Size(max = 160) String fullName,
            @NotBlank @Email String email,
            @Size(max = 160) String companyName,
            @Size(max = 32) String phone
    ) {
    }

    public record UpdateCustomerRequest(
            @NotBlank @Size(max = 160) String fullName,
            @NotBlank @Email String email,
            @Size(max = 160) String companyName,
            @Size(max = 32) String phone,
            @Size(max = 24) String status
    ) {
    }

    public record CustomerResponse(
            Long id, String customerCode, String fullName,
            String companyName, String email, String phone, String status) {
        static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.getId(), c.getCustomerCode(), c.getFullName(),
                    c.getCompanyName(), c.getEmail(), c.getPhone(), c.getStatus());
        }
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CUSTOMER:CREATE')")
    @Transactional
    @Operation(summary = "Create a customer")
    public ResponseEntity<ApiResponse<CustomerResponse>> create(@Valid @RequestBody CreateCustomerRequest req) {
        Long orgId = requireOrgId();
        Customer customer = new Customer(orgId, req.customerCode().trim().toUpperCase(),
                req.fullName().trim(), req.email().trim().toLowerCase());
        customer.setCompanyName(req.companyName());
        customer.setPhone(req.phone());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Customer created", CustomerResponse.from(customerRepository.save(customer))));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMER:UPDATE')")
    @Transactional
    @Operation(summary = "Update customer details")
    public ApiResponse<CustomerResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateCustomerRequest req) {
        Customer c = customerRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
        c.updateDetails(req.fullName().trim(), req.email().trim().toLowerCase(),
                req.companyName(), req.phone(), req.status());
        return ApiResponse.ok("Customer updated", CustomerResponse.from(customerRepository.save(c)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMER:UPDATE')")
    @Transactional
    @Operation(summary = "Deactivate customer")
    public ApiResponse<CustomerResponse> deactivate(@PathVariable Long id) {
        Customer c = customerRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
        c.setStatus("INACTIVE");
        return ApiResponse.ok("Customer deactivated", CustomerResponse.from(customerRepository.save(c)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMER:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Get single customer profile")
    public ApiResponse<CustomerResponse> get(@PathVariable Long id) {
        Customer c = customerRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
        return ApiResponse.ok(CustomerResponse.from(c));
    }

    @GetMapping("/{id}/orders")
    @PreAuthorize("hasAuthority('CUSTOMER:READ') and hasAuthority('ORDER:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Get order history for customer")
    public ApiResponse<PageResponse<OrderResponse>> orders(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long orgId = requireOrgId();
        customerRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
        return ApiResponse.ok(orderService.searchOrders(
                orgId, null, id, null,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by("createdAt").descending())));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CUSTOMER:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Search and list organization customers")
    public ApiResponse<PageResponse<CustomerResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        String normalized = (search != null && !search.isBlank()) ? search.trim() : null;
        return ApiResponse.ok(PageResponse.from(
                customerRepository.search(requireOrgId(), normalized,
                        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").descending()))
                        .map(CustomerResponse::from)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
