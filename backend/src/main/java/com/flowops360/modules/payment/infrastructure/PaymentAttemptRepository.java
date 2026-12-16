package com.flowops360.modules.payment.infrastructure;

import com.flowops360.modules.payment.domain.PaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    List<PaymentAttempt> findByOrganizationIdAndPaymentIdOrderByAttemptNumberAsc(Long organizationId, Long paymentId);
}
