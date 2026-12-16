package com.flowops360.modules.payment.api;

import com.flowops360.modules.payment.application.PaymentService;
import com.flowops360.modules.payment.application.dto.PaymentDtos.InitiatePaymentRequest;
import com.flowops360.modules.payment.application.dto.PaymentDtos.PaymentResponse;
import com.flowops360.modules.payment.application.dto.PaymentDtos.RetryPaymentRequest;
import com.flowops360.modules.payment.domain.PaymentStatus;
import com.flowops360.shared.application.ApiResponse;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.TenantAccessDeniedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Idempotent payment initiation, retries & tracking")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PAYMENT:INITIATE')")
    @Operation(summary = "Initiate payment for a CONFIRMED order (requires Idempotency-Key)")
    public ResponseEntity<ApiResponse<PaymentResponse>> initiate(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody InitiatePaymentRequest request) {
        PaymentResponse response = paymentService.initiatePayment(requireOrgId(), idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Payment processed", response));
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("hasAuthority('PAYMENT:INITIATE')")
    @Operation(summary = "Retry a FAILED or PENDING payment")
    public ApiResponse<PaymentResponse> retry(
            @PathVariable Long id,
            @Valid @RequestBody RetryPaymentRequest request) {
        return ApiResponse.ok("Payment retry executed",
                paymentService.retryPayment(requireOrgId(), id, request.paymentToken()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('PAYMENT:INITIATE')")
    @Operation(summary = "Cancel an unsettled payment")
    public ApiResponse<PaymentResponse> cancel(
            @PathVariable Long id,
            @RequestParam(defaultValue = "Cancelled by operator") String reason) {
        return ApiResponse.ok("Payment cancelled", paymentService.cancelPayment(requireOrgId(), id, reason));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENT:READ')")
    @Operation(summary = "Get payment details and attempt history")
    public ApiResponse<PaymentResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(paymentService.getPayment(requireOrgId(), id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENT:READ')")
    @Operation(summary = "Search and paginate organization payments")
    public ApiResponse<PageResponse<PaymentResponse>> list(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(paymentService.search(
                requireOrgId(), status, orderId, search, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
