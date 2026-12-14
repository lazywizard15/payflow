package com.payflow.payment;

import com.payflow.account.AccountBalanceService;
import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerRepository;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final LedgerRepository ledger;
    private final AccountBalanceService accounts;
    private final MongoTemplate mongo;

    public PaymentService(PaymentRepository payments, LedgerRepository ledger,
            AccountBalanceService accounts, MongoTemplate mongo) {
        this.payments = payments;
        this.ledger = ledger;
        this.accounts = accounts;
        this.mongo = mongo;
    }

    @Transactional
    public Payment create(String merchantId, String idempotencyKey, CreatePaymentRequest request) {
        if (request.sourceAccount().equals(request.destinationAccount())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Source and destination must differ");
        }
        String fingerprint = fingerprint(request);
        var existing = payments.findByMerchantIdAndIdempotencyKey(merchantId, idempotencyKey);
        if (existing.isPresent()) return match(existing.get(), request);

        Instant now = Instant.now();
        Payment payment = new Payment(UUID.randomUUID().toString(), merchantId, idempotencyKey, fingerprint,
                request.sourceAccount(), request.destinationAccount(), request.amount(), request.currency(),
                "CREATED", now, now, null, null, null);
        try {
            return payments.insert(payment);
        } catch (DuplicateKeyException e) {
            // Another request won the unique-key race; the client can safely retry this key.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Concurrent request; retry with the same idempotency key", e);
        }
    }

    @Transactional
    public Payment authorize(String merchantId, String paymentId) {
        Payment payment = requirePayment(merchantId, paymentId);
        if (payment.status().equals("AUTHORIZED") || payment.status().equals("CAPTURED")
                || payment.status().equals("SETTLED")) return payment;
        requireStatus(payment, "CREATED", "Only a created payment can be authorized");
        accounts.hold(merchantId, payment.sourceAccount(), payment.currency(), payment.amount());
        return updateStatus(payment, "AUTHORIZED", "authorizedAt");
    }

    @Transactional
    public Payment capture(String merchantId, String paymentId) {
        Payment payment = requirePayment(merchantId, paymentId);
        if (payment.status().equals("CAPTURED") || payment.status().equals("SETTLED")) return payment;
        requireStatus(payment, "AUTHORIZED", "Only an authorized payment can be captured");
        accounts.capture(merchantId, payment.sourceAccount(), payment.destinationAccount(),
                payment.currency(), payment.amount());
        Instant now = Instant.now();
        ledger.insert(List.of(
                new LedgerEntry(UUID.randomUUID().toString(), payment.id(), payment.sourceAccount(),
                        "DEBIT", payment.amount(), payment.currency(), now),
                new LedgerEntry(UUID.randomUUID().toString(), payment.id(), payment.destinationAccount(),
                        "CREDIT", payment.amount(), payment.currency(), now)
        ));
        return updateStatus(payment, "CAPTURED", "capturedAt");
    }

    @Transactional
    public Payment settle(String merchantId, String paymentId) {
        Payment payment = requirePayment(merchantId, paymentId);
        if (payment.status().equals("SETTLED")) return payment;
        requireStatus(payment, "CAPTURED", "Only a captured payment can be settled");
        accounts.settle(merchantId, payment.destinationAccount(), payment.currency(), payment.amount());
        return updateStatus(payment, "SETTLED", "settledAt");
    }

    @Transactional
    public Payment cancel(String merchantId, String paymentId) {
        Payment payment = requirePayment(merchantId, paymentId);
        if (payment.status().equals("CANCELLED")) return payment;
        if (payment.status().equals("AUTHORIZED")) {
            accounts.releaseHold(merchantId, payment.sourceAccount(), payment.currency(), payment.amount());
        } else {
            requireStatus(payment, "CREATED", "Only a created or authorized payment can be cancelled");
        }
        return updateStatus(payment, "CANCELLED", null);
    }

    @Transactional
    public Payment fail(String merchantId, String paymentId) {
        Payment payment = requirePayment(merchantId, paymentId);
        if (payment.status().equals("FAILED")) return payment;
        if (payment.status().equals("AUTHORIZED")) {
            accounts.releaseHold(merchantId, payment.sourceAccount(), payment.currency(), payment.amount());
        } else {
            requireStatus(payment, "CREATED", "Only a created or authorized payment can fail");
        }
        return updateStatus(payment, "FAILED", null);
    }

    public Payment get(String merchantId, String paymentId) {
        return requirePayment(merchantId, paymentId);
    }

    public List<LedgerEntry> ledger(String merchantId, String paymentId) {
        requirePayment(merchantId, paymentId);
        return ledger.findByPaymentId(paymentId);
    }

    private Payment requirePayment(String merchantId, String paymentId) {
        return payments.findByIdAndMerchantId(paymentId, merchantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    private void requireStatus(Payment payment, String expected, String message) {
        if (!payment.status().equals(expected)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    message + " (current state: " + payment.status() + ")");
        }
    }

    private Payment updateStatus(Payment payment, String status, String timestampField) {
        Instant now = Instant.now();
        Update update = new Update().set("status", status).set("updatedAt", now);
        if (timestampField != null) update.set(timestampField, now);
        Payment changed = mongo.findAndModify(
                Query.query(Criteria.where("id").is(payment.id()).and("status").is(payment.status())),
                update, FindAndModifyOptions.options().returnNew(true), Payment.class);
        if (changed == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Payment state changed concurrently; reload before retrying");
        }
        return changed;
    }

    private Payment match(Payment previous, CreatePaymentRequest request) {
        boolean sameRequest = previous.sourceAccount().equals(request.sourceAccount())
                && previous.destinationAccount().equals(request.destinationAccount())
                && previous.amount().compareTo(request.amount()) == 0
                && previous.currency().equals(request.currency());
        if (!sameRequest) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency key used with different payment details");
        }
        return previous;
    }

    private String fingerprint(CreatePaymentRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateLengthPrefixed(digest, request.sourceAccount());
            updateLengthPrefixed(digest, request.destinationAccount());
            updateLengthPrefixed(digest, request.amount().setScale(2).toPlainString());
            updateLengthPrefixed(digest, request.currency());
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private void updateLengthPrefixed(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
