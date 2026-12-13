package org.crochet.payment.dto;

import jakarta.validation.constraints.NotBlank;

public record CapturePaymentRequest(
        @NotBlank(message = "Order ID is required") String orderId) {
}
