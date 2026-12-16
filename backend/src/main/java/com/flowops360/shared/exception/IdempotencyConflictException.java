package com.flowops360.shared.exception;

public class IdempotencyConflictException extends BusinessException {

    public IdempotencyConflictException(String message) {
        super(ErrorCode.IDEMPOTENCY_CONFLICT, message);
    }
}
