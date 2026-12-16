package com.flowops360.modules.payment.api;

import com.flowops360.modules.payment.application.PaymentWebhookService;
import com.flowops360.modules.payment.application.dto.PaymentDtos.WebhookAckResponse;
import com.flowops360.shared.application.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment-webhooks")
@Tag(name = "Payment Webhooks", description = "HMAC-verified asynchronous payment provider callbacks")
public class PaymentWebhookController {

    private final PaymentWebhookService webhookService;

    public PaymentWebhookController(PaymentWebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/{provider}")
    @Operation(summary = "Receive and verify payment provider webhook event")
    public ApiResponse<WebhookAckResponse> receive(
            @PathVariable String provider,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload) {
        WebhookAckResponse ack = webhookService.processWebhook(provider, signature, rawPayload);
        return ApiResponse.ok(ack.duplicate() ? "Duplicate webhook ignored" : "Webhook processed", ack);
    }
}
