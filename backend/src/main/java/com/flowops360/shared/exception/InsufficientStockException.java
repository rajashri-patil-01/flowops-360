package com.flowops360.shared.exception;

public class InsufficientStockException extends BusinessException {

    public InsufficientStockException(Long productId, Long warehouseId, int requested, int available) {
        super(ErrorCode.INSUFFICIENT_STOCK,
                "Insufficient stock for product " + productId + " in warehouse " + warehouseId
                        + " (requested=" + requested + ", available=" + available + ")");
    }
}
