package com.flowops360.shared.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.exception.ErrorCode;
import com.flowops360.shared.infrastructure.observability.FlowOpsMetrics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-IP fixed-window API rate limiter supporting distributed Redis counters with local fallback.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class RateLimitFilter extends OncePerRequestFilter {

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;
    private final FlowOpsMetrics metrics;
    private final boolean enabled;
    private final boolean trustForwardedHeaders;
    private final int generalLimitPerMinute;
    private final int authLimitPerMinute;
    private final Map<String, WindowCounter> localCounters = new ConcurrentHashMap<>();

    public RateLimitFilter(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper,
            FlowOpsMetrics metrics,
            boolean enabled,
            int generalLimitPerMinute,
            int authLimitPerMinute
    ) {
        this(redisTemplateProvider, objectMapper, metrics, enabled, false, generalLimitPerMinute, authLimitPerMinute);
    }

    @Autowired
    public RateLimitFilter(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper,
            FlowOpsMetrics metrics,
            @Value("${flowops.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${flowops.security.trust-forwarded-headers:false}") boolean trustForwardedHeaders,
            @Value("${flowops.security.rate-limit.requests-per-minute:120}") int generalLimitPerMinute,
            @Value("${flowops.security.rate-limit.auth-requests-per-minute:20}") int authLimitPerMinute
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.enabled = enabled;
        this.trustForwardedHeaders = trustForwardedHeaders;
        this.generalLimitPerMinute = generalLimitPerMinute;
        this.authLimitPerMinute = authLimitPerMinute;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        if (path.startsWith("/actuator/health")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAuth = path.startsWith("/api/v1/auth");
        int limit = isAuth ? authLimitPerMinute : generalLimitPerMinute;
        String bucketScope = isAuth ? "auth" : "api";
        String clientIp = extractIp(request);
        long minuteEpoch = Instant.now().getEpochSecond() / 60;
        String key = "rl:" + bucketScope + ":" + clientIp + ":" + minuteEpoch;

        long count = incrementCounter(key);
        if (count > limit) {
            metrics.recordRateLimitBlocked();
            response.setStatus(ErrorCode.RATE_LIMIT_EXCEEDED.getHttpStatus().value());
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiResponse<Void> body = ApiResponse.error(
                    ErrorCode.RATE_LIMIT_EXCEEDED.getCode(),
                    "Rate limit exceeded for " + bucketScope + " endpoints. Retry later.",
                    null);
            response.getWriter().write(objectMapper.writeValueAsString(body));
            return;
        }

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, limit - count)));
        filterChain.doFilter(request, response);
    }

    private long incrementCounter(String key) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                Long val = redis.opsForValue().increment(key);
                if (val != null && val == 1L) {
                    redis.expire(key, Duration.ofSeconds(65));
                }
                if (val != null) {
                    return val;
                }
            } catch (Exception ignored) {
                // Fall back to JVM window counter cleanly if Redis is unreachable
            }
        }
        long nowMin = Instant.now().getEpochSecond() / 60;
        if (localCounters.size() > 5000) {
            localCounters.entrySet().removeIf(e -> e.getValue().minuteEpoch < nowMin);
        }
        WindowCounter wc = localCounters.computeIfAbsent(key, k -> new WindowCounter(nowMin));
        return wc.counter.incrementAndGet();
    }

    private String extractIp(HttpServletRequest req) {
        if (trustForwardedHeaders) {
            String fwd = req.getHeader("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                return fwd.split(",")[0].trim();
            }
        }
        return req.getRemoteAddr() != null ? req.getRemoteAddr() : "unknown";
    }

    private static final class WindowCounter {
        final long minuteEpoch;
        final AtomicInteger counter = new AtomicInteger(0);

        WindowCounter(long minuteEpoch) {
            this.minuteEpoch = minuteEpoch;
        }
    }
}
