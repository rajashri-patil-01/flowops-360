package com.flowops360.modules.tenant.application.port;

import java.math.BigDecimal;

/**
 * Provider abstraction for SaaS subscription billing (sandboxed by default unless live gateway configured).
 */
public interface BillingProviderPort {

    String providerName();

    BillingChargeResult chargeSubscription(Long organizationId, String planCode, String billingCycle,
                                           BigDecimal amount, String currency);

    record BillingChargeResult(boolean succeeded, String invoiceReference, String failureReason) {
    }
}
