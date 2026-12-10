package org.crochet.payment.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.crochet.payment.enums.PlanType;
import org.crochet.payment.service.PaymentProvider;
import org.crochet.payment.service.PaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.math.BigDecimal;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @GetMapping("/prices")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Map<String, BigDecimal>> getPrices() {
        return ResponseEntity.ok(paymentService.getPrices());
    }

    @PostMapping("/create")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<PaymentProvider.PaymentOrderResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request) {
        PaymentProvider.PaymentOrderResponse response = paymentService.createPayment(
                request.paymentMethod(),
                request.planType(),
                request.returnUrl(),
                request.cancelUrl());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/capture")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Map<String, Object>> capturePayment(@Valid @RequestBody CapturePaymentRequest request) {
        boolean success = paymentService.capturePayment(request.orderId());
        if (success) {
            return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Payment captured successfully"));
        } else {
            return ResponseEntity.badRequest().body(Map.of("status", "FAILED", "message", "Payment capture failed"));
        }
    }

    public record CreatePaymentRequest(
            @NotBlank(message = "Payment method is required") String paymentMethod,
            @NotNull(message = "Plan type is required") PlanType planType,
            @NotBlank(message = "Return URL is required") String returnUrl,
            @NotBlank(message = "Cancel URL is required") String cancelUrl) {
    }

    public record CapturePaymentRequest(
            @NotBlank(message = "Order ID is required") String orderId) {
    }
}
