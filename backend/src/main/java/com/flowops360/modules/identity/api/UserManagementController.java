package com.flowops360.modules.identity.api;

import com.flowops360.modules.identity.domain.Role;
import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.RefreshTokenRepository;
import com.flowops360.modules.identity.infrastructure.RoleRepository;
import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "User Management", description = "Organization team member provisioning, RBAC roles & account status")
public class UserManagementController {

    private static final List<String> ALLOWED_ORG_ROLES = List.of(
            "ORGANIZATION_ADMIN", "SALES_MANAGER", "INVENTORY_MANAGER",
            "WAREHOUSE_STAFF", "FINANCE_MANAGER", "CUSTOMER"
    );

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;

    public UserManagementController(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            SubscriptionService subscriptionService,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
    }

    public record CreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank String roleName
    ) {
    }

    public record UpdateUserStatusRequest(
            @NotBlank String status,
            Boolean unlockAccount,
            String roleName
    ) {
    }

    public record UserSummaryResponse(
            Long id, String email, String fullName, String status,
            List<String> roles, boolean locked, int failedLoginAttempts,
            Instant lastLoginAt, Instant createdAt) {
        static UserSummaryResponse from(User u) {
            return new UserSummaryResponse(
                    u.getId(), u.getEmail(), u.getFullName(), u.getStatus(),
                    u.getRoles().stream().map(Role::getName).sorted().toList(),
                    u.isAccountLocked(Instant.now()), u.getFailedLoginAttempts(),
                    u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('USER:MANAGE')")
    @Transactional(readOnly = true)
    @Operation(summary = "List organization users with roles and security status")
    public ApiResponse<PageResponse<UserSummaryResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(
                userRepository.findByOrganizationIdOrderByCreatedAtDesc(
                        requireOrgId(), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                        .map(UserSummaryResponse::from)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('USER:MANAGE')")
    @Transactional
    @Operation(summary = "Create and assign role to a new user inside the current organization")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> create(@Valid @RequestBody CreateUserRequest req) {
        Long orgId = requireOrgId();
        String email = req.email().trim().toLowerCase();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("Email already registered: " + email);
        }
        String roleCode = req.roleName().trim().toUpperCase();
        if (!ALLOWED_ORG_ROLES.contains(roleCode)) {
            throw new BusinessException("Unsupported role: " + roleCode);
        }
        subscriptionService.enforceUserQuota(orgId);
        Role role = roleRepository.findByNameAndOrganizationIdIsNull(roleCode)
                .orElseThrow(() -> new BusinessException("System role missing: " + roleCode));

        User user = new User(orgId, email, passwordEncoder.encode(req.password()), req.fullName().trim());
        user.getRoles().add(role);
        User saved = userRepository.save(user);
        auditService.record("USER_CREATED", "USER", saved.getId(), null,
                Map.of("email", saved.getEmail(), "role", roleCode));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("User added to organization", UserSummaryResponse.from(saved)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('USER:MANAGE')")
    @Transactional
    @Operation(summary = "Update user status, unlock lockout, or update assigned role")
    public ApiResponse<UserSummaryResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest req) {
        Long orgId = requireOrgId();
        User user = userRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        String nextStatus = req.status().trim().toUpperCase();
        if (!nextStatus.equals("ACTIVE") && !nextStatus.equals("DISABLED")) {
            throw new BusinessException("Status must be ACTIVE or DISABLED");
        }
        if ("DISABLED".equals(nextStatus) && user.getId().equals(TenantContext.getUserId())) {
            throw new BusinessException("You cannot disable your own active administrator account.");
        }
        user.setStatus(nextStatus);
        if ("DISABLED".equals(nextStatus)) {
            refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getId())
                    .forEach(t -> {
                        t.revoke();
                        refreshTokenRepository.save(t);
                    });
        }
        if (Boolean.TRUE.equals(req.unlockAccount())) {
            user.unlock();
        }
        if (req.roleName() != null && !req.roleName().isBlank()) {
            String roleCode = req.roleName().trim().toUpperCase();
            if (!ALLOWED_ORG_ROLES.contains(roleCode)) {
                throw new BusinessException("Unsupported role: " + roleCode);
            }
            Role role = roleRepository.findByNameAndOrganizationIdIsNull(roleCode)
                    .orElseThrow(() -> new BusinessException("System role missing: " + roleCode));
            user.getRoles().clear();
            user.getRoles().add(role);
        }
        User saved = userRepository.save(user);
        auditService.record("USER_UPDATED", "USER", saved.getId(), null,
                Map.of("status", saved.getStatus(), "unlocked", Boolean.TRUE.equals(req.unlockAccount())));
        return ApiResponse.ok("User updated", UserSummaryResponse.from(saved));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
