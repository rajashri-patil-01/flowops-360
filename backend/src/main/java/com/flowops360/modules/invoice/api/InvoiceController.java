package com.flowops360.modules.invoice.api;

import com.flowops360.modules.invoice.application.InvoiceService;
import com.flowops360.modules.invoice.application.dto.InvoiceDtos.CancelInvoiceRequest;
import com.flowops360.modules.invoice.application.dto.InvoiceDtos.InvoiceResponse;
import com.flowops360.modules.invoice.domain.InvoiceStatus;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Invoices", description = "Immutable invoicing, PDF download & credit note management")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVOICE:READ')")
    @Operation(summary = "Search and paginate organization invoices")
    public ApiResponse<PageResponse<InvoiceResponse>> list(
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(invoiceService.search(
                requireOrgId(), status, search, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVOICE:READ')")
    @Operation(summary = "Get invoice details, line items and credit notes")
    public ApiResponse<InvoiceResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(invoiceService.getInvoice(requireOrgId(), id));
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('INVOICE:READ')")
    @Operation(summary = "Download immutable PDF invoice")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        Long orgId = requireOrgId();
        InvoiceResponse invoice = invoiceService.getInvoice(orgId, id);
        byte[] pdf = invoiceService.renderPdf(orgId, id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(invoice.invoiceNumber() + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('ORDER:CANCEL')")
    @Operation(summary = "Cancel invoice and issue credit note")
    public ApiResponse<InvoiceResponse> cancel(
            @PathVariable Long id,
            @Valid @RequestBody CancelInvoiceRequest request) {
        return ApiResponse.ok("Invoice cancelled and credit note issued",
                invoiceService.cancelWithCreditNote(requireOrgId(), id, request.reason()));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
