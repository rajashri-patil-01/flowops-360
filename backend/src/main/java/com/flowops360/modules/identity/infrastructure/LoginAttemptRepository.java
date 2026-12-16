package com.flowops360.modules.identity.infrastructure;

import com.flowops360.modules.identity.domain.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {
    long countByEmailAndSuccessFalseAndAttemptedAtAfter(String email, Instant since);
}
