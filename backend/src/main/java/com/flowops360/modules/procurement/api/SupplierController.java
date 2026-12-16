package com.flowops360.modules.procurement.api;

import com.flowops360.modules.procurement.domain.Supplier;
import com.flowops360.modules.procurement.infrastructure.SupplierRepository;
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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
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

import java.util.Map;

@RestController
@RequestMapping("/api/v1/suppliers")
@Tag(name = "Suppliers", description = "Vendor and procurement supplier directory")
public class SupplierController {

    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public SupplierController(SupplierRepository supplierRepository, AuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    public record CreateSupplierRequest(
            @NotBlank @Size(max = 48) String code,
            @NotBlank @Size(max = 180) String name,
            @Size(max = 150) String contactName,
            @NotBlank @Email String email,
            @Size(max = 32) String phone,
            @Min(1) Integer leadTimeDays
    ) {
    }

    public record UpdateSupplierRequest(
            @NotBlank @Size(max = 180) String name,
            @Size(max = 150) String contactName,
            @NotBlank @Email String email,
            @Size(max = 32) String phone,
            @Min(1) Integer leadTimeDays,
            @Size(max = 24) String status
    ) {
    }

    public record SupplierResponse(
            Long id, String code, String name, String contactName,
            String email, String phone, int leadTimeDays, String status) {
        static SupplierResponse from(Supplier s) {
            return new SupplierResponse(s.getId(), s.getCode(), s.getName(), s.getContactName(),
                    s.getEmail(), s.getPhone(), s.getLeadTimeDays(), s.getStatus());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY:READ') or hasAuthority('WAREHOUSE:READ')")
    @Transactional(readOnly = true)
    @Operation(summary = "Search organization suppliers")
    public ApiResponse<PageResponse<SupplierResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        String norm = (search != null && !search.isBlank()) ? search.trim() : null;
        return ApiResponse.ok(PageResponse.from(
                supplierRepository.search(requireOrgId(), norm,
                        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").descending()))
                        .map(SupplierResponse::from)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('WAREHOUSE:WRITE') or hasAuthority('INVENTORY:ADJUST')")
    @Transactional
    @Operation(summary = "Create supplier")
    public ResponseEntity<ApiResponse<SupplierResponse>> create(@Valid @RequestBody CreateSupplierRequest req) {
        Long orgId = requireOrgId();
        String code = req.code().trim().toUpperCase();
        if (supplierRepository.findByOrganizationIdAndCode(orgId, code).isPresent()) {
            throw new ConflictException("Supplier code already exists: " + code);
        }
        int lead = req.leadTimeDays() != null ? req.leadTimeDays() : 7;
        Supplier saved = supplierRepository.save(new Supplier(
                orgId, code, req.name().trim(), req.contactName(),
                req.email().trim().toLowerCase(), req.phone(), lead));
        auditService.record("SUPPLIER_CREATED", "SUPPLIER", saved.getId(), null, Map.of("code", code));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Supplier created", SupplierResponse.from(saved)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('WAREHOUSE:WRITE') or hasAuthority('INVENTORY:ADJUST')")
    @Transactional
    @Operation(summary = "Update supplier")
    public ApiResponse<SupplierResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateSupplierRequest req) {
        Supplier s = supplierRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
        int lead = req.leadTimeDays() != null ? req.leadTimeDays() : s.getLeadTimeDays();
        s.updateDetails(req.name().trim(), req.contactName(), req.email().trim().toLowerCase(),
                req.phone(), lead, req.status());
        return ApiResponse.ok("Supplier updated", SupplierResponse.from(supplierRepository.save(s)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('WAREHOUSE:WRITE') or hasAuthority('INVENTORY:ADJUST')")
    @Transactional
    @Operation(summary = "Deactivate supplier")
    public ApiResponse<SupplierResponse> deactivate(@PathVariable Long id) {
        Supplier s = supplierRepository.findByIdAndOrganizationId(id, requireOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
        s.updateDetails(s.getName(), s.getContactName(), s.getEmail(), s.getPhone(), s.getLeadTimeDays(), "INACTIVE");
        return ApiResponse.ok("Supplier deactivated", SupplierResponse.from(supplierRepository.save(s)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
