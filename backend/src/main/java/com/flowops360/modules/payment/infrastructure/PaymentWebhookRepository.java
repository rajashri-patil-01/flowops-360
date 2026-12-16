package com.flowops360.modules.payment.infrastructure;

import com.flowops360.modules.payment.domain.PaymentWebhook;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentWebhookRepository extends JpaRepository<PaymentWebhook, Long> {

    Optional<PaymentWebhook> findByProviderAndExternalEventId(String provider, String externalEventId);
}
