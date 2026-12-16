package com.flowops360.modules.identity.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {

    private final String secret;
    private final long accessExpirationMs;
    private final String issuer;
    private SecretKey signingKey;

    public JwtService(
            @Value("${flowops.security.jwt.secret}") String secret,
            @Value("${flowops.security.jwt.access-token-expiration-ms:900000}") long accessExpirationMs,
            @Value("${flowops.security.jwt.issuer:flowops360}") String issuer
    ) {
        this.secret = secret;
        this.accessExpirationMs = accessExpirationMs;
        this.issuer = issuer;
    }

    @PostConstruct
    void initKey() {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes (256 bits) for HS256");
        }
        this.signingKey = Keys.hmacShaKeyFor(bytes);
    }

    public String generateAccessToken(Long userId, Long organizationId, String email,
                                      List<String> roles, List<String> permissions) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(email)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(accessExpirationMs)))
                .claim("uid", userId)
                .claim("roles", roles)
                .claim("perms", permissions);

        if (organizationId != null) {
            builder.claim("orgId", organizationId);
        }
        return builder.signWith(signingKey).compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
