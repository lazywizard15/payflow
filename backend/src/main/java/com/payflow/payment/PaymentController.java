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
    public Payment get(@PathVariable String id) {
        return payments.get(id);
    }

    @GetMapping("/{id}/ledger")
    public List<LedgerEntry> ledger(@PathVariable String id) {
        return payments.ledger(id);
    }
}
