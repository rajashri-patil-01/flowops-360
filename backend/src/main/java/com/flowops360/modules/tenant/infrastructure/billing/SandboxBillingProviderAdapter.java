package com.flowops360.modules.tenant.infrastructure.billing;

import com.flowops360.modules.tenant.application.port.BillingProviderPort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class SandboxBillingProviderAdapter implements BillingProviderPort {

    @Override
    public String providerName() {
        return "SANDBOX_BILLING";
    }

    @Override
    public BillingChargeResult chargeSubscription(Long organizationId, String planCode, String billingCycle,
                                                  BigDecimal amount, String currency) {
        String ref = "SUB-" + organizationId + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return new BillingChargeResult(true, ref, null);
    }
}
