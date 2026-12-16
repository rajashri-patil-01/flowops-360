package com.flowops360.modules.identity.security;

import com.flowops360.modules.identity.domain.User;
import com.flowops360.modules.identity.infrastructure.UserRepository;
import com.flowops360.shared.application.TenantContext;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7).trim();
        try {
            Claims claims = jwtService.parseClaims(token);
            Long userId = claims.get("uid", Long.class);
            Long orgId = claims.get("orgId", Long.class);
            List<String> roles = extractStringList(claims.get("roles"));
            List<String> perms = extractStringList(claims.get("perms"));

            if (userId == null) {
                throw new IllegalArgumentException("Missing user ID claim");
            }
            User dbUser = userRepository.findById(userId)
                    .orElseThrow(() -> new IllegalArgumentException("User no longer exists"));
            if (!"ACTIVE".equalsIgnoreCase(dbUser.getStatus()) || dbUser.isAccountLocked(Instant.now())) {
                throw new IllegalArgumentException("User account is disabled or locked");
            }

            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            roles.forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
            perms.forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));

            boolean superAdmin = roles.contains("SUPER_ADMIN");
            TenantContext.setContext(orgId, userId, superAdmin);

            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected JWT authentication: {}", ex.getMessage());
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    private List<String> extractStringList(Object raw) {
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
