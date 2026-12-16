package com.flowops360.shared.application;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Standardized enterprise REST response envelope used across all /api/v1 endpoints.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        ErrorDetail error,
        Map<String, Object> meta,
        Instant timestamp
) {

    public static <T> ApiResponse<T> ok(T data) {
        return ok("Success", data);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(
                true,
                message,
                data,
                null,
                Map.of("correlationId", CorrelationIdHolder.getOrGenerate()),
                Instant.now()
        );
    }

    public static <T> ApiResponse<T> error(String code, String message, Map<String, String> fieldErrors) {
        return new ApiResponse<>(
                false,
                message,
                null,
                new ErrorDetail(code, message, fieldErrors),
                Map.of("correlationId", CorrelationIdHolder.getOrGenerate()),
                Instant.now()
        );
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ErrorDetail(
            String code,
            String detail,
            Map<String, String> fieldErrors
    ) {
    }
}
