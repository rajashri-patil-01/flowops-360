package com.flowops360.modules.invoice.infrastructure;

import com.flowops360.modules.invoice.domain.CreditNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreditNoteRepository extends JpaRepository<CreditNote, Long> {

    List<CreditNote> findByOrganizationIdAndInvoiceIdOrderByIssuedAtDesc(Long organizationId, Long invoiceId);
}
