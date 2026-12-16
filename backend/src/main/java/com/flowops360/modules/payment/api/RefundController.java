package com.flowops360.modules.payment.api;

import com.flowops360.modules.payment.application.RefundService;
import com.flowops360.modules.payment.application.dto.RefundDtos.CreateRefundRequest;
import com.flowops360.modules.payment.application.dto.RefundDtos.RefundResponse;
import com.flowops360.modules.payment.application.dto.RefundDtos.RejectRefundRequest;
import com.flowops360.modules.payment.domain.RefundStatus;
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
@RequestMapping("/api/v1/refunds")
@Tag(name = "Refunds", description = "Full/partial refunds, approval workflow & duplicate protection")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('REFUND:PROCESS')")
    @Operation(summary = "Request a full or partial refund (requires Idempotency-Key)")
    public ResponseEntity<ApiResponse<RefundResponse>> requestRefund(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateRefundRequest request) {
        RefundResponse response = refundService.requestRefund(requireOrgId(), idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Refund recorded", response));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('REFUND:PROCESS')")
    @Operation(summary = "Approve and execute a pending refund")
    public ApiResponse<RefundResponse> approve(@PathVariable Long id) {
        return ApiResponse.ok("Refund approved and executed",
                refundService.approveAndExecuteRefund(requireOrgId(), id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('REFUND:PROCESS')")
    @Operation(summary = "Reject a pending refund request")
    public ApiResponse<RefundResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRefundRequest request) {
        return ApiResponse.ok("Refund rejected",
                refundService.rejectRefund(requireOrgId(), id, request.reason()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENT:READ')")
    @Operation(summary = "List organization refunds")
    public ApiResponse<PageResponse<RefundResponse>> list(
            @RequestParam(required = false) RefundStatus status,
            @RequestParam(required = false) Long paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(refundService.search(
                requireOrgId(), status, paymentId, PageRequest.of(Math.max(page, 0), boundedSize)));
    }

    private Long requireOrgId() {
        Long orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new TenantAccessDeniedException("Organization context is missing");
        }
        return orgId;
    }
}
