package com.flowops360.modules.order.domain;

import com.flowops360.shared.domain.BaseTenantEntity;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order extends BaseTenantEntity {

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "order_number", nullable = false, length = 64)
    private String orderNumber;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 36)
    private OrderStatus status = OrderStatus.DRAFT;

    @Column(name = "payment_status", nullable = false, length = 32)
    private String paymentStatus = "UNPAID";

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "subtotal_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotalAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "shipping_address", columnDefinition = "json")
    private String shippingAddressJson;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
    }

    public Order(Long organizationId, Long customerId, String orderNumber, String currency,
                 String shippingAddressJson, String notes) {
        setOrganizationId(organizationId);
        this.customerId = customerId;
        this.orderNumber = orderNumber;
        this.currency = currency != null ? currency.toUpperCase() : "INR";
        this.shippingAddressJson = shippingAddressJson;
        this.notes = notes;
        this.status = OrderStatus.DRAFT;
        this.paymentStatus = "UNPAID";
    }

    public void addItem(OrderItem item) {
        requireDraftForMutation();
        BigDecimal existingOrderDiscount = extractOrderLevelDiscount();
        this.items.add(item);
        recalculateTotals(existingOrderDiscount);
    }

    public void removeItem(Long orderItemId) {
        requireDraftForMutation();
        BigDecimal existingOrderDiscount = extractOrderLevelDiscount();
        boolean removed = this.items.removeIf(i -> orderItemId.equals(i.getId()));
        if (!removed) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Order item not found: " + orderItemId);
        }
        recalculateTotals(existingOrderDiscount);
    }

    private BigDecimal extractOrderLevelDiscount() {
        BigDecimal itemDiscounts = this.items.stream()
                .map(OrderItem::getDiscountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return this.discountAmount.subtract(itemDiscounts).max(BigDecimal.ZERO);
    }

    public void recalculateTotals(BigDecimal orderLevelDiscount) {
        BigDecimal sub = BigDecimal.ZERO;
        BigDecimal itemDiscounts = BigDecimal.ZERO;
        BigDecimal taxes = BigDecimal.ZERO;

        for (OrderItem item : items) {
            BigDecimal gross = item.getUnitPrice()
                    .multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            sub = sub.add(gross);
            itemDiscounts = itemDiscounts.add(item.getDiscountAmount());
            taxes = taxes.add(item.getTaxAmount());
        }

        BigDecimal safeOrderDiscount = orderLevelDiscount != null
                ? orderLevelDiscount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        if (safeOrderDiscount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Order discount cannot be negative");
        }
        BigDecimal netSubtotalAfterItems = sub.subtract(itemDiscounts).max(BigDecimal.ZERO);
        if (safeOrderDiscount.compareTo(netSubtotalAfterItems) > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Order discount (" + safeOrderDiscount + ") cannot exceed net item subtotal (" + netSubtotalAfterItems + ")");
        }
        BigDecimal totalDiscount = itemDiscounts.add(safeOrderDiscount);
        BigDecimal computedTotal = sub.subtract(totalDiscount).add(taxes).max(BigDecimal.ZERO);

        this.subtotalAmount = sub;
        this.discountAmount = totalDiscount;
        this.taxAmount = taxes;
        this.totalAmount = computedTotal.setScale(2, RoundingMode.HALF_UP);
    }

    public void transitionTo(OrderStatus nextStatus) {
        if (!this.status.canTransitionTo(nextStatus)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Invalid order transition: " + this.status + " -> " + nextStatus);
        }
        this.status = nextStatus;
        if (nextStatus == OrderStatus.CONFIRMED) {
            this.confirmedAt = Instant.now();
        } else if (nextStatus == OrderStatus.CANCELLED) {
            this.cancelledAt = Instant.now();
        }
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public void markPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
        if ("PAID".equals(paymentStatus)) {
            this.expiresAt = null;
        }
    }

    private void requireDraftForMutation() {
        if (this.status != OrderStatus.DRAFT) {
            throw new BusinessException("Order items can only be modified while in DRAFT status");
        }
    }

    public Long getCustomerId() { return customerId; }
    public String getOrderNumber() { return orderNumber; }
    public OrderStatus getStatus() { return status; }
    public String getPaymentStatus() { return paymentStatus; }
    public String getCurrency() { return currency; }
    public BigDecimal getSubtotalAmount() { return subtotalAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getShippingAddressJson() { return shippingAddressJson; }
    public String getNotes() { return notes; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public List<OrderItem> getItems() { return items; }
}
