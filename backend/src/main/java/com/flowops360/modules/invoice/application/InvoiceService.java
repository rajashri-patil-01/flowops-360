package com.flowops360.modules.invoice.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.customer.domain.Customer;
import com.flowops360.modules.customer.infrastructure.CustomerRepository;
import com.flowops360.modules.invoice.application.dto.InvoiceDtos.InvoiceResponse;
import com.flowops360.modules.invoice.domain.CreditNote;
import com.flowops360.modules.invoice.domain.Invoice;
import com.flowops360.modules.invoice.domain.InvoiceItem;
import com.flowops360.modules.invoice.domain.InvoiceSequence;
import com.flowops360.modules.invoice.domain.InvoiceStatus;
import com.flowops360.modules.invoice.infrastructure.CreditNoteRepository;
import com.flowops360.modules.invoice.infrastructure.InvoiceRepository;
import com.flowops360.modules.invoice.infrastructure.InvoiceSequenceRepository;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.order.domain.OrderItem;
import com.flowops360.modules.order.infrastructure.OrderRepository;
import com.flowops360.modules.tenant.domain.Organization;
import com.flowops360.modules.tenant.domain.TenantConfiguration;
import com.flowops360.modules.tenant.infrastructure.OrganizationRepository;
import com.flowops360.modules.tenant.infrastructure.TenantConfigurationRepository;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ResourceNotFoundException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.flowops360.shared.infrastructure.outbox.OutboxService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceSequenceRepository sequenceRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final OrganizationRepository organizationRepository;
    private final TenantConfigurationRepository tenantConfigurationRepository;
    private final InvoicePdfRenderer pdfRenderer;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceSequenceRepository sequenceRepository,
            CreditNoteRepository creditNoteRepository,
            OrderRepository orderRepository,
            CustomerRepository customerRepository,
            OrganizationRepository organizationRepository,
            TenantConfigurationRepository tenantConfigurationRepository,
            InvoicePdfRenderer pdfRenderer,
            AuditService auditService,
            OutboxService outboxService,
            ObjectMapper objectMapper
    ) {
        this.invoiceRepository = invoiceRepository;
        this.sequenceRepository = sequenceRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.organizationRepository = organizationRepository;
        this.tenantConfigurationRepository = tenantConfigurationRepository;
        this.pdfRenderer = pdfRenderer;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.objectMapper = objectMapper;
    }

    /**
     * Generates an immutable invoice for a paid order, strictly preventing duplicates per orderId.
     */
    @Transactional
    public InvoiceResponse generateForPaidOrder(Long orgId, Long orderId, Long paymentId) {
        Optional<Invoice> existing = invoiceRepository.findWithItemsByOrderIdAndOrganizationId(orderId, orgId);
        if (existing.isPresent()) {
            List<CreditNote> notes = creditNoteRepository.findByOrganizationIdAndInvoiceIdOrderByIssuedAtDesc(
                    orgId, existing.get().getId());
            return InvoiceResponse.from(existing.get(), notes, true);
        }

        Order order = orderRepository.findWithItemsByIdAndOrganizationId(orderId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        Customer customer = customerRepository.findByIdAndOrganizationId(order.getCustomerId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", order.getCustomerId()));

        int year = Year.now().getValue();
        long seqNum = nextSequenceValue(orgId, year);
        String prefix = tenantConfigurationRepository.findByOrganizationId(orgId)
                .map(TenantConfiguration::getInvoicePrefix)
                .orElse("INV");
        String invoiceNumber = String.format("%s-%d-%06d", prefix, year, seqNum);

        String billingJson = serializeBillingSnapshot(customer, order);
        Instant now = Instant.now();
        Invoice invoice = new Invoice(
                orgId,
                order.getId(),
                paymentId,
                invoiceNumber,
                order.getCurrency(),
                order.getSubtotalAmount(),
                order.getDiscountAmount(),
                order.getTaxAmount(),
                order.getTotalAmount(),
                billingJson,
                now,
                now.plus(15, ChronoUnit.DAYS)
        );

        for (OrderItem oi : order.getItems()) {
            invoice.getItems().add(new InvoiceItem(
                    orgId, invoice, oi.getId(), oi.getSkuSnapshot(), oi.getProductNameSnapshot(),
                    oi.getQuantity(), oi.getUnitPrice(), oi.getDiscountAmount(),
                    oi.getTaxAmount(), oi.getLineTotal()));
        }

        Invoice saved = invoiceRepository.saveAndFlush(invoice);
        auditService.record("INVOICE_GENERATED", "INVOICE", saved.getId(), null,
                Map.of("invoiceNumber", saved.getInvoiceNumber(), "orderId", order.getId(),
                        "totalAmount", saved.getTotalAmount()));
        outboxService.publish(orgId, "INVOICE", saved.getId(), "InvoiceGenerated", "invoice.generated",
                Map.of("invoiceId", saved.getId(), "invoiceNumber", saved.getInvoiceNumber(),
                        "orderId", order.getId(), "totalAmount", saved.getTotalAmount()));

        return InvoiceResponse.from(saved, List.of(), true);
    }

    /**
     * Cancels an invoice via a formal Credit Note workflow (never deleting or mutating financial line totals).
     */
    @Transactional
    public InvoiceResponse cancelWithCreditNote(Long orgId, Long invoiceId, String reason) {
        Invoice invoice = invoiceRepository.findWithItemsByIdAndOrganizationId(invoiceId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        invoice.markCancelled(reason);
        Invoice saved = invoiceRepository.save(invoice);

        CreditNote note = new CreditNote(
                orgId,
                saved.getId(),
                null,
                "CN-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                saved.getTotalAmount(),
                saved.getCurrency(),
                "Invoice cancellation: " + reason,
                TenantContext.getUserId()
        );
        creditNoteRepository.save(note);
        auditService.record("INVOICE_CANCELLED_WITH_CREDIT_NOTE", "INVOICE", saved.getId(), null,
                Map.of("creditNoteNumber", note.getCreditNoteNumber(), "amount", note.getAmount()));

        List<CreditNote> notes = creditNoteRepository.findByOrganizationIdAndInvoiceIdOrderByIssuedAtDesc(orgId, saved.getId());
        return InvoiceResponse.from(saved, notes, true);
    }

    @Transactional
    public void recordRefundCreditNoteIfInvoiced(Long orgId, Long orderId, Long refundId, BigDecimal amount, String reason) {
        invoiceRepository.findWithItemsByOrderIdAndOrganizationId(orderId, orgId).ifPresent(invoice -> {
            if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
                return;
            }
            invoice.markPartiallyCredited();
            invoiceRepository.save(invoice);

            CreditNote note = new CreditNote(
                    orgId,
                    invoice.getId(),
                    refundId,
                    "CN-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                    amount,
                    invoice.getCurrency(),
                    "Refund adjustment: " + reason,
                    TenantContext.getUserId()
            );
            creditNoteRepository.save(note);
        });
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long orgId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithItemsByIdAndOrganizationId(invoiceId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        List<CreditNote> notes = creditNoteRepository.findByOrganizationIdAndInvoiceIdOrderByIssuedAtDesc(orgId, invoiceId);
        return InvoiceResponse.from(invoice, notes, true);
    }

    @Transactional(readOnly = true)
    public byte[] renderPdf(Long orgId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findWithItemsByIdAndOrganizationId(invoiceId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        String orgName = organizationRepository.findById(orgId)
                .map(Organization::getName)
                .orElse("Organization #" + orgId);
        List<CreditNote> notes = creditNoteRepository.findByOrganizationIdAndInvoiceIdOrderByIssuedAtDesc(orgId, invoiceId);
        return pdfRenderer.render(invoice, orgName, notes);
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> search(Long orgId, InvoiceStatus status, String search, Pageable pageable) {
        String normalized = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<InvoiceResponse> page = invoiceRepository.search(orgId, status, normalized, pageable)
                .map(inv -> InvoiceResponse.from(inv, List.of(), false));
        return PageResponse.from(page);
    }

    private long nextSequenceValue(Long orgId, int year) {
        InvoiceSequence seq = sequenceRepository.findForUpdate(orgId, year).orElseGet(() -> {
            try {
                return sequenceRepository.saveAndFlush(new InvoiceSequence(orgId, year));
            } catch (DataIntegrityViolationException ex) {
                return sequenceRepository.findForUpdate(orgId, year)
                        .orElseThrow(() -> new BusinessException("Unable to acquire invoice sequence"));
            }
        });
        long val = seq.nextValue();
        sequenceRepository.save(seq);
        return val;
    }

    private String serializeBillingSnapshot(Customer customer, Order order) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "customerId", customer.getId(),
                    "customerCode", customer.getCustomerCode(),
                    "fullName", customer.getFullName(),
                    "email", customer.getEmail(),
                    "orderNumber", order.getOrderNumber()
            ));
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }
}
