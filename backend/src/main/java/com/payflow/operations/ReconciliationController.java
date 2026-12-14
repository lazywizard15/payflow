package com.payflow.operations;

import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerRepository;
import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/operations")
public class ReconciliationController {
    private final PaymentRepository payments;
    private final LedgerRepository ledger;

    public ReconciliationController(PaymentRepository payments, LedgerRepository ledger) {
        this.payments = payments;
        this.ledger = ledger;
    }

    public record Check(String paymentId, boolean balanced, String detail) {}
    public record Summary(int inspected, int exceptions, List<Check> checks) {}

    @GetMapping("/reconcile")
    public Summary reconcile(@RequestHeader("X-Merchant-Id") String merchantId) {
        var recent = payments.findByMerchantId(merchantId,
                PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        var checks = recent.stream().map(this::validate).toList();
        return new Summary(checks.size(), (int) checks.stream().filter(c -> !c.balanced()).count(), checks);
    }

    private Check validate(Payment payment) {
        if (!List.of("CAPTURED", "SETTLED", "COMPLETED").contains(payment.status())) {
            return new Check(payment.id(), true, "No posted journal expected for " + payment.status());
        }
        List<LedgerEntry> entries = ledger.findByPaymentId(payment.id());
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (LedgerEntry entry : entries) {
            if (!Objects.equals(entry.currency(), payment.currency()) || !Objects.equals(entry.paymentId(), payment.id())) {
                return new Check(payment.id(), false, "Currency or payment ID mismatch");
            }
            if ("DEBIT".equals(entry.direction())) debits = debits.add(entry.amount());
            else if ("CREDIT".equals(entry.direction())) credits = credits.add(entry.amount());
            else return new Check(payment.id(), false, "Unexpected journal direction");
        }
        boolean valid = entries.size() == 2
                && debits.compareTo(payment.amount()) == 0
                && credits.compareTo(payment.amount()) == 0;
        return new Check(payment.id(), valid, valid ? "Balanced" : "Journal entries missing or unbalanced");
    }
}
