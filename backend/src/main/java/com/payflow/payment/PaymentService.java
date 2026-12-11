package com.payflow.payment;

import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final LedgerRepository ledger;

    public PaymentService(PaymentRepository payments, LedgerRepository ledger) {
        this.payments = payments;
        this.ledger = ledger;
    }

    @Transactional
    public Payment create(String merchantId, String idempotencyKey, CreatePaymentRequest request) {
        if (request.sourceAccount().equals(request.destinationAccount())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Source and destination must differ");
        }
        String fingerprint = fingerprint(request);
        var existing = payments.findByMerchantIdAndIdempotencyKey(merchantId, idempotencyKey);
        if (existing.isPresent()) return match(existing.get(), fingerprint);

        Instant now = Instant.now();
        String id = UUID.randomUUID().toString();
        Payment payment = new Payment(id, merchantId, idempotencyKey, fingerprint,
                request.sourceAccount(), request.destinationAccount(),
                request.amount(), request.currency(), "COMPLETED", now);
        try {
            payments.insert(payment);
            ledger.insert(List.of(
                    new LedgerEntry(UUID.randomUUID().toString(), id, request.sourceAccount(),
                            "DEBIT", request.amount(), request.currency(), now),
                    new LedgerEntry(UUID.randomUUID().toString(), id, request.destinationAccount(),
                            "CREDIT", request.amount(), request.currency(), now)
            ));
            return payment;
        } catch (DuplicateKeyException e) {
            // Another request won the unique-key race; transaction must be aborted.
            // Client can safely retry with the same idempotency key.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Concurrent request; retry with the same idempotency key", e);
        }
    }

    private Payment match(Payment previous, String fingerprint) {
        if (!previous.requestFingerprint().equals(fingerprint)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key used with different payment details");
        }
        return previous;
    }

    public Payment get(String paymentId) {
        return payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    public List<LedgerEntry> ledger(String paymentId) {
        get(paymentId);
        return ledger.findByPaymentId(paymentId);
    }

    private String fingerprint(CreatePaymentRequest request) {
        String canonical = String.join("|", request.sourceAccount(), request.destinationAccount(),
                request.amount().setScale(2).toPlainString(), request.currency());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
