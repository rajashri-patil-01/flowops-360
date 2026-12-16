package com.flowops360.shared.exception;

public class SubscriptionLimitExceededException extends BusinessException {

    public SubscriptionLimitExceededException(String message) {
        super(ErrorCode.SUBSCRIPTION_LIMIT_EXCEEDED, message);
    }
}
