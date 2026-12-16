# FlowOps 360 — Enterprise Security Architecture & Controls

## 1. Authentication & Token Lifecycle
- **Stateless JWT Access Tokens (`HS256`)** signed via `${JWT_SECRET}` (`>= 32` bytes); short-lived access tokens paired with opaque cryptographic **Refresh Tokens** (`refresh_tokens` table, rotated & revoked on `/api/v1/auth/refresh` and `/api/v1/auth/logout`).
- **Password Hashing**: `BCryptPasswordEncoder` with work factor `12`.
- **Brute-Force Protection & Audit**:
  - `login_attempts` table (`LoginAttempt.java`) records IP address, user-agent, outcome, and timestamp for every login attempt.
  - `User` tracks `failedLoginAttempts`, `lockedUntil`, and `lastLoginAt`. After `flowops.security.max-failed-login-attempts` (default `5`) consecutive failed attempts, logins return HTTP `423 Locked` (`ErrorCode.ACCOUNT_LOCKED`) for `lock-duration-minutes` (default `15`).
  - Passwords reset securely via time-limited single-use tokens in `password_reset_tokens` (`flowops.security.expose-dev-reset-token` is strictly `false` in base/prod and enabled only in `dev`/`test`).
- **Filter Context Hygiene**: `JwtAuthenticationFilter` clears both `SecurityContextHolder` and `TenantContext` inside a `finally` block after each request.

## 2. API Security & Hardening
- **Rate Limiting (`RateLimitFilter`)**: Per-IP fixed-window limiter using distributed Redis counters (`StringRedisTemplate`) with automatic `ConcurrentHashMap` fallback. Default limits: `120 req/min` general API, `20 req/min` auth routes; returns `429 Too Many Requests` with `Retry-After: 60` and `ErrorCode.RATE_LIMIT_EXCEEDED`.
- **Security Headers (`SecurityConfig`)**:
  - `Content-Security-Policy: default-src 'self'; frame-ancestors 'none'; object-src 'none'`
  - `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`
  - HSTS enabled (`includeSubDomains = true`, `maxAge = 31536000`) and conditional HTTPS channel enforcement via `flowops.security.require-https`.
- **CORS**: Strict allowlist via `CORS_ALLOWED_ORIGINS` (`allowCredentials(false)` with explicit bearer header authorization).
- **Observability Route Protection**: In `prod`, `flowops.security.protect-observability=true` restricts `/actuator/prometheus`, `/v3/api-docs/**`, and `/swagger-ui/**` to `SUPER_ADMIN` / `PLATFORM_ADMIN` while keeping `/actuator/health` open for load balancer readiness checks.
- **Upload & Payload Guardrails**: Multipart file size and request limit capped at `5MB` (`spring.servlet.multipart.max-file-size` / `max-swallow-size`).
- **PCI Compliance**: Payment tokenization only (`SandboxPaymentGatewayAdapter`); raw card numbers fail Bean Validation before persistence. Webhook payloads require valid HMAC-SHA256 signatures (`X-Webhook-Signature`) verified with constant-time `MessageDigest.isEqual`.

## 3. Multi-Tenant Data Isolation
- Every domain table enforces `organization_id` foreign-key scoping; Hibernate tenant filters (`TenantHibernateFilterAspect`), explicit `...AndOrganizationId` JPQL queries, and batch `CustomerRepository.findByOrganizationIdAndIdIn` prevent cross-tenant IDOR reads.
- `FinancialEventConsumer` verifies consistency between RabbitMQ `X-Organization-Id` message header and payload `organizationId` before dispatching side effects.
- Background schedulers (`StockReservationExpiryScheduler`, `PaymentTimeoutScheduler`) bind and clear `TenantContext` per organization slice.

## 4. Secrets & Static Scan Policy
- All credentials (`DB_PASSWORD`, `JWT_SECRET`, `PAYMENT_WEBHOOK_SECRET`, `ANALYTICS_INTERNAL_KEY`, `RABBITMQ_PASSWORD`, `REDIS_PASSWORD`) are injected exclusively through environment variables or AWS Secrets Manager.
- OWASP ZAP baseline scan configuration is defined in `ops/security/zap-baseline.yaml`, and Trivy + `npm audit` run in `.github/workflows/ci-cd.yml`.
