package com.flowops360.shared.infrastructure.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByOrganizationIdAndIdempotencyKeyAndHttpMethodAndRequestPath(
            Long organizationId, String idempotencyKey, String httpMethod, String requestPath);
}
