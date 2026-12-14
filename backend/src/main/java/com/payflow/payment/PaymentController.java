package com.payflow.payment;

import com.payflow.ledger.LedgerEntry;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Payment create(@RequestHeader("X-Merchant-Id") String merchantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        if (merchantId.isBlank() || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid merchant or idempotency key");
        }
        return payments.create(merchantId, idempotencyKey, request);
    }

    @GetMapping("/{id}")
    public Payment get(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.get(merchantId, id);
    }

    @GetMapping("/{id}/ledger")
    public List<LedgerEntry> ledger(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.ledger(merchantId, id);
    }

    @PostMapping("/{id}/authorize")
    public Payment authorize(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.authorize(merchantId, id);
    }

    @PostMapping("/{id}/capture")
    public Payment capture(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.capture(merchantId, id);
    }

    @PostMapping("/{id}/settle")
    public Payment settle(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.settle(merchantId, id);
    }

    @PostMapping("/{id}/cancel")
    public Payment cancel(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.cancel(merchantId, id);
    }

    @PostMapping("/{id}/fail")
    public Payment fail(@RequestHeader("X-Merchant-Id") String merchantId, @PathVariable String id) {
        return payments.fail(merchantId, id);
    }
}
