package com.flowops360.modules.identity.api;

import com.flowops360.modules.identity.domain.LoginAttempt;
import com.flowops360.modules.identity.domain.PasswordResetToken;
import com.flowops360.modules.identity.domain.Permission;
import com.flowops360.modules.identity.domain.Role;
import com.flowops360.modules.identity.domain.RefreshToken;
import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.LoginAttemptRepository;
import com.flowops360.modules.identity.infrastructure.PasswordResetTokenRepository;
import com.flowops360.modules.identity.infrastructure.RefreshTokenRepository;
import com.flowops360.modules.identity.infrastructure.RoleRepository;
import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.modules.identity.security.JwtService;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.domain.TenantConfiguration;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.modules.tenant.infrastructure.TenantConfigurationRepository;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ConflictException;
import com.flowops360.shared.exception.ErrorCode;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.observability.FlowOpsMetrics;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Tenant onboarding, user signup, JWT login, refresh rotation & password reset")
public class AuthController {

    private final OrganizationRepository organizationRepository;
    private final TenantConfigurationRepository tenantConfigurationRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final LoginAttemptRepository loginAttemptRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SubscriptionService subscriptionService;
    private final FlowOpsMetrics metrics;
    private final long refreshExpirationMs;
    private final boolean exposeDevResetToken;
    private final boolean trustForwardedHeaders;
    private final int maxFailedAttempts;
    private final int lockDurationMinutes;

    public AuthController(
            OrganizationRepository organizationRepository,
            TenantConfigurationRepository tenantConfigurationRepository,
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            LoginAttemptRepository loginAttemptRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            SubscriptionService subscriptionService,
            FlowOpsMetrics metrics,
            @Value("${flowops.security.jwt.refresh-token-expiration-ms:604800000}") long refreshExpirationMs,
            @Value("${flowops.security.expose-dev-reset-token:false}") boolean exposeDevResetToken,
            @Value("${flowops.security.trust-forwarded-headers:false}") boolean trustForwardedHeaders,
            @Value("${flowops.security.login-lockout.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${flowops.security.login-lockout.lock-duration-minutes:15}") int lockDurationMinutes
    ) {
        this.organizationRepository = organizationRepository;
        this.tenantConfigurationRepository = tenantConfigurationRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.loginAttemptRepository = loginAttemptRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.subscriptionService = subscriptionService;
        this.metrics = metrics;
        this.refreshExpirationMs = refreshExpirationMs;
        this.exposeDevResetToken = exposeDevResetToken;
        this.trustForwardedHeaders = trustForwardedHeaders;
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockDurationMinutes = lockDurationMinutes;
    }

    public record RegisterOrganizationRequest(
            @NotBlank @Size(max = 64) String organizationCode,
            @NotBlank @Size(max = 160) String organizationName,
            @NotBlank @Email String adminEmail,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(max = 150) String fullName
    ) {
    }

    public record RegisterUserRequest(
            @NotBlank @Size(max = 64) String organizationCode,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(max = 150) String fullName
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ForgotPasswordRequest(@NotBlank @Email String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {
    }

    public record ForgotPasswordResponse(String message, String devResetToken) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            Long userId,
            Long organizationId,
            String email,
            String fullName,
            List<String> roles,
            List<String> permissions
    ) {
    }

    @PostMapping("/register-organization")
    @Transactional
    @Operation(summary = "Register a new organization with an ORGANIZATION_ADMIN user")
    public ResponseEntity<ApiResponse<AuthResponse>> registerOrganization(
            @Valid @RequestBody RegisterOrganizationRequest request) {
        String orgCode = request.organizationCode().trim().toUpperCase();
        if (organizationRepository.findByCode(orgCode).isPresent()) {
            throw new ConflictException("Organization code already exists: " + orgCode);
        }
        String email = request.adminEmail().trim().toLowerCase();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("Email already registered: " + email);
        }

        Organization org = organizationRepository.save(
                new Organization(orgCode, request.organizationName().trim(), email, "INR"));
        tenantConfigurationRepository.save(new TenantConfiguration(org.getId()));

        Role adminRole = roleRepository.findByNameAndOrganizationIdIsNull("ORGANIZATION_ADMIN")
                .orElseThrow(() -> new IllegalStateException("System role ORGANIZATION_ADMIN missing"));

        User user = new User(org.getId(), email, passwordEncoder.encode(request.password()), request.fullName().trim());
        user.getRoles().add(adminRole);
        User savedUser = userRepository.save(user);

        TenantContext.setContext(org.getId(), savedUser.getId(), false);
        try {
            subscriptionService.startTrialSubscription(org.getId());
        } finally {
            TenantContext.clear();
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Organization registered", issueAuthResponse(savedUser, UUID.randomUUID().toString())));
    }

    @PostMapping("/register")
    @Transactional
    @Operation(summary = "Register a new member user inside an existing organization")
    public ResponseEntity<ApiResponse<AuthResponse>> registerUser(@Valid @RequestBody RegisterUserRequest request) {
        String orgCode = request.organizationCode().trim().toUpperCase();
        Organization org = organizationRepository.findByCode(orgCode)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", orgCode));
        String email = request.email().trim().toLowerCase();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("Email already registered: " + email);
        }

        subscriptionService.enforceUserQuota(org.getId());
        Role customerRole = roleRepository.findByNameAndOrganizationIdIsNull("CUSTOMER")
                .orElseThrow(() -> new IllegalStateException("System role CUSTOMER missing"));

        User user = new User(org.getId(), email, passwordEncoder.encode(request.password()), request.fullName().trim());
        user.getRoles().add(customerRole);
        User savedUser = userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("User registered", issueAuthResponse(savedUser, UUID.randomUUID().toString())));
    }

    @PostMapping("/login")
    @Transactional(noRollbackFor = BusinessException.class)
    @Operation(summary = "Authenticate user with lockout protection and issue JWT + rotating refresh token")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        String email = request.email().trim().toLowerCase();
        String ip = resolveClientIp(httpRequest);
        String ua = httpRequest != null ? httpRequest.getHeader("User-Agent") : null;

        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            loginAttemptRepository.save(new LoginAttempt(null, email, ip, ua, false, "USER_NOT_FOUND"));
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            loginAttemptRepository.save(new LoginAttempt(user.getOrganizationId(), email, ip, ua, false, "INACTIVE"));
            throw new BusinessException(ErrorCode.FORBIDDEN, "User account is not active");
        }
        Instant now = Instant.now();
        if (user.isAccountLocked(now)) {
            loginAttemptRepository.save(new LoginAttempt(user.getOrganizationId(), email, ip, ua, false, "ACCOUNT_LOCKED"));
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED,
                    "Account temporarily locked due to repeated failed login attempts");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(maxFailedAttempts, lockDurationMinutes);
            userRepository.save(user);
            if (user.isAccountLocked(now)) {
                metrics.recordLoginLocked();
            }
            loginAttemptRepository.save(new LoginAttempt(
                    user.getOrganizationId(), email, ip, ua, false, "BAD_CREDENTIALS"));
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
        }

        user.recordSuccessfulLogin();
        userRepository.save(user);
        loginAttemptRepository.save(new LoginAttempt(user.getOrganizationId(), email, ip, ua, true, null));
        return ApiResponse.ok("Login successful", issueAuthResponse(user, UUID.randomUUID().toString()));
    }

    private String resolveClientIp(HttpServletRequest req) {
        if (req == null) return "local";
        if (trustForwardedHeaders) {
            String fwd = req.getHeader("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                return fwd.split(",")[0].trim();
            }
        }
        return req.getRemoteAddr();
    }

    @PostMapping("/refresh")
    @Transactional
    @Operation(summary = "Rotate refresh token and issue fresh JWT access token")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        String hash = sha256(request.refreshToken().trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid refresh token"));

        if (!existing.isActive(Instant.now())) {
            // Replay of revoked token revokes whole token family to prevent session hijacking
            refreshTokenRepository.findByTokenFamilyAndRevokedAtIsNull(existing.getTokenFamily())
                    .forEach(t -> {
                        t.revoke();
                        refreshTokenRepository.save(t);
                    });
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Refresh token expired or revoked");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "User not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "User account is inactive");
        }

        String rawNextRefresh = UUID.randomUUID() + "." + UUID.randomUUID();
        String nextHash = sha256(rawNextRefresh);
        existing.rotate(nextHash);
        refreshTokenRepository.save(existing);

        return ApiResponse.ok("Token refreshed",
                issueAuthResponseWithRawToken(user, rawNextRefresh, nextHash, existing.getTokenFamily()));
    }

    @PostMapping("/logout")
    @Transactional
    @Operation(summary = "Revoke refresh token on sign-out")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshRequest request) {
        String hash = sha256(request.refreshToken().trim());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            refreshTokenRepository.findByTokenFamilyAndRevokedAtIsNull(token.getTokenFamily())
                    .forEach(t -> {
                        t.revoke();
                        refreshTokenRepository.save(t);
                    });
        });
        return ApiResponse.ok("Logged out", null);
    }

    @PostMapping("/forgot-password")
    @Transactional
    @Operation(summary = "Generate a single-use password reset token")
    public ApiResponse<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String email = request.email().trim().toLowerCase();
        String exposedToken = null;
        var userOpt = userRepository.findByEmail(email);
        if (userOpt.isPresent()) {
            String rawToken = "RST-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            passwordResetTokenRepository.save(new PasswordResetToken(
                    userOpt.get().getId(), sha256(rawToken), Instant.now().plus(30, ChronoUnit.MINUTES)));
            if (exposeDevResetToken) {
                exposedToken = rawToken;
            }
        }
        return ApiResponse.ok(new ForgotPasswordResponse(
                "If an account exists for that email, reset instructions have been generated.", exposedToken));
    }

    @PostMapping("/reset-password")
    @Transactional
    @Operation(summary = "Verify password reset token and update password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        PasswordResetToken reset = passwordResetTokenRepository.findByTokenHash(sha256(request.token().trim()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid or expired reset token"));
        if (!reset.isValid(Instant.now())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Reset token expired or already used");
        }
        User user = userRepository.findById(reset.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", reset.getUserId()));
        user.updatePasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getId())
                .forEach(t -> {
                    t.revoke();
                    refreshTokenRepository.save(t);
                });
        reset.markUsed();
        passwordResetTokenRepository.save(reset);
        return ApiResponse.ok("Password reset successful", null);
    }

    private AuthResponse issueAuthResponse(User user, String tokenFamily) {
        String rawRefresh = UUID.randomUUID() + "." + UUID.randomUUID();
        String hash = sha256(rawRefresh);
        return issueAuthResponseWithRawToken(user, rawRefresh, hash, tokenFamily);
    }

    private AuthResponse issueAuthResponseWithRawToken(
            User user, String rawRefresh, String refreshHash, String tokenFamily) {
        refreshTokenRepository.save(new RefreshToken(
                user.getId(), refreshHash, tokenFamily, Instant.now().plusMillis(refreshExpirationMs)));

        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        List<String> permissions = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getCode)
                .distinct()
                .sorted()
                .toList();
        String accessToken = jwtService.generateAccessToken(
                user.getId(), user.getOrganizationId(), user.getEmail(), roles, permissions);
        return new AuthResponse(accessToken, rawRefresh, user.getId(), user.getOrganizationId(),
                user.getEmail(), user.getFullName(), roles, permissions);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
