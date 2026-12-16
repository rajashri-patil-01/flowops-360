package com.flowops360.shared.exception;

public class TenantAccessDeniedException extends BusinessException {

    public TenantAccessDeniedException(String message) {
        super(ErrorCode.TENANT_ACCESS_DENIED, message);
    }
}
