package com.flowops360.shared.application;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * Propagates request correlation IDs across HTTP requests, structured logs, outbox events, and downstream services.
 */
public final class CorrelationIdHolder {

    public static final String HEADER_NAME = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";
    private static final ThreadLocal<String> CORRELATION_ID = new ThreadLocal<>();

    private CorrelationIdHolder() {
    }

    public static String getOrGenerate() {
        String current = CORRELATION_ID.get();
        if (current == null || current.isBlank()) {
            current = UUID.randomUUID().toString();
            set(current);
        }
        return current;
    }

    public static String get() {
        return CORRELATION_ID.get();
    }

    public static void set(String correlationId) {
        CORRELATION_ID.set(correlationId);
        MDC.put(MDC_KEY, correlationId);
    }

    public static void clear() {
        CORRELATION_ID.remove();
        MDC.remove(MDC_KEY);
    }
}
