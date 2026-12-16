package com.flowops360.modules.invoice.infrastructure;

import com.flowops360.modules.invoice.domain.InvoiceSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InvoiceSequenceRepository extends JpaRepository<InvoiceSequence, InvoiceSequence.InvoiceSequenceId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM InvoiceSequence s WHERE s.id.organizationId = :orgId AND s.id.fiscalYear = :year")
    Optional<InvoiceSequence> findForUpdate(@Param("orgId") Long organizationId, @Param("year") int fiscalYear);
}
