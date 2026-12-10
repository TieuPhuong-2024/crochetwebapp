package org.crochet.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.crochet.payment.enums.PlanType;

public record CreatePaymentRequest(
        @NotBlank(message = "Payment method is required") String paymentMethod,
        @NotNull(message = "Plan type is required") PlanType planType,
        @NotBlank(message = "Return URL is required") String returnUrl,
        @NotBlank(message = "Cancel URL is required") String cancelUrl) {
}
