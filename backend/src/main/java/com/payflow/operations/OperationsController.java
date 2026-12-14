package com.payflow.operations;

import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRepository;
import com.payflow.account.Account;
import com.payflow.account.AccountRepository;
import com.payflow.account.CreateAccountRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/operations")
public class OperationsController {
    private final PaymentRepository payments;
    private final AccountRepository accounts;

    public OperationsController(PaymentRepository payments, AccountRepository accounts) {
        this.payments = payments;
        this.accounts = accounts;
    }

    @GetMapping("/payments")
    public List<Payment> payments(@RequestHeader("X-Merchant-Id") String merchantId) {
        return payments.findByMerchantId(merchantId, PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();
    }

    @GetMapping("/accounts")
    public List<Account> accounts(@RequestHeader("X-Merchant-Id") String merchantId) {
        return accounts.findByMerchantIdOrderByAccountNumberAsc(merchantId);
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public Account createAccount(@RequestHeader("X-Merchant-Id") String merchantId,
            @Valid @RequestBody CreateAccountRequest request) {
        if (merchantId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Merchant identifier is required");
        }
        Account account = new Account(UUID.randomUUID().toString(), merchantId,
                request.accountNumber().trim(), request.currency(), request.initialBalance().setScale(2),
                new BigDecimal("0.00"), Instant.now());
        try {
            return accounts.insert(account);
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An account with that ID and currency already exists", duplicate);
        }
    }
}
