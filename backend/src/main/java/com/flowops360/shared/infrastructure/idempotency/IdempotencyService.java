package com.flowops360.shared.infrastructure.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.shared.exception.IdempotencyConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Guarantees atomic idempotent execution for critical write APIs (order creation, payments, refunds).
 */
@Service
public class IdempotencyService {

    private static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private final IdempotencyRecordRepository repository;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyRecordRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public <T> T executeIdempotent(
            Long organizationId,
            String idempotencyKey,
            String httpMethod,
            String requestPath,
            Object requestPayload,
            Class<T> responseType,
            Supplier<T> action
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return action.get();
        }

        String requestHash = hashPayload(requestPayload);
        Optional<IdempotencyRecord> existingOpt = repository
                .findByOrganizationIdAndIdempotencyKeyAndHttpMethodAndRequestPath(
                        organizationId, idempotencyKey, httpMethod, requestPath);

        if (existingOpt.isPresent()) {
            return resolveExisting(existingOpt.get(), requestHash, responseType);
        }

        IdempotencyRecord record = new IdempotencyRecord(
                organizationId, idempotencyKey, httpMethod, requestPath, requestHash, Instant.now().plus(DEFAULT_TTL));
        try {
            repository.saveAndFlush(record);
        } catch (DataIntegrityViolationException ex) {
            IdempotencyRecord concurrent = repository
                    .findByOrganizationIdAndIdempotencyKeyAndHttpMethodAndRequestPath(
                            organizationId, idempotencyKey, httpMethod, requestPath)
                    .orElseThrow(() -> new IdempotencyConflictException("Concurrent duplicate request detected"));
            return resolveExisting(concurrent, requestHash, responseType);
        }

        T result = action.get();
        record.markCompleted(200, serialize(result));
        repository.save(record);
        return result;
    }

    private <T> T resolveExisting(IdempotencyRecord existing, String requestHash, Class<T> responseType) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException("Idempotency-Key was already used with a different request payload");
        }
        if (!"COMPLETED".equals(existing.getStatus())) {
            throw new IdempotencyConflictException("A request with this Idempotency-Key is currently in progress");
        }
        try {
            return objectMapper.readValue(existing.getResponseBody(), responseType);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize cached idempotent response", e);
        }
    }

    private String hashPayload(Object payload) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(payload);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json);
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Failed to compute request hash", e);
        }
    }

    private String serialize(Object result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize idempotent response", e);
        }
    }
}
