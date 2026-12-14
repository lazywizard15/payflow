package com.payflow.account;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountBalanceService {
    private final MongoTemplate mongo;
    private final AccountRepository accounts;

    public AccountBalanceService(MongoTemplate mongo, AccountRepository accounts) {
        this.mongo = mongo;
        this.accounts = accounts;
    }

    public Account hold(String merchantId, String accountNumber, String currency, BigDecimal amount) {
        Query query = accountQuery(merchantId, accountNumber, currency)
                .addCriteria(Criteria.where("availableBalance").gte(amount));
        Account changed = mongo.findAndModify(query,
                new Update().inc("availableBalance", amount.negate())
                        .inc("heldBalance", amount).set("updatedAt", Instant.now()),
                FindAndModifyOptions.options().returnNew(true), Account.class);
        if (changed != null) return changed;
        Account existing = requireAccount(merchantId, accountNumber, currency);
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Insufficient available balance for account " + existing.accountNumber());
    }

    public void releaseHold(String merchantId, String accountNumber, String currency, BigDecimal amount) {
        mutateHeldBalance(merchantId, accountNumber, currency, amount.negate(), amount);
    }

    public void capture(String merchantId, String sourceAccount, String destinationAccount,
            String currency, BigDecimal amount) {
        mutateHeldBalance(merchantId, sourceAccount, currency, amount.negate(), BigDecimal.ZERO);
        mutateHeldBalance(merchantId, destinationAccount, currency, amount, BigDecimal.ZERO);
    }

    public void settle(String merchantId, String accountNumber, String currency, BigDecimal amount) {
        mutateHeldBalance(merchantId, accountNumber, currency, amount.negate(), amount);
    }

    private void mutateHeldBalance(String merchantId, String accountNumber, String currency,
            BigDecimal heldDelta, BigDecimal availableDelta) {
        BigDecimal minimumHeld = heldDelta.signum() < 0 ? heldDelta.negate() : BigDecimal.ZERO;
        Query query = accountQuery(merchantId, accountNumber, currency)
                .addCriteria(Criteria.where("heldBalance").gte(minimumHeld));
        Account changed = mongo.findAndModify(query,
                new Update().inc("heldBalance", heldDelta).inc("availableBalance", availableDelta)
                        .set("updatedAt", Instant.now()),
                FindAndModifyOptions.options().returnNew(true), Account.class);
        if (changed == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Account balance changed or held funds are unavailable");
        }
    }

    private Account requireAccount(String merchantId, String accountNumber, String currency) {
        return accounts.findByMerchantIdAndAccountNumberAndCurrency(merchantId, accountNumber, currency)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Account not found for this merchant and currency"));
    }

    private Query accountQuery(String merchantId, String accountNumber, String currency) {
        return Query.query(Criteria.where("merchantId").is(merchantId)
                .and("accountNumber").is(accountNumber)
                .and("currency").is(currency));
    }
}
