package com.payflow.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "payflow.demo", name = "seed-enabled", havingValue = "true")
public class DemoAccountBootstrap implements ApplicationRunner {
    private final AccountRepository accounts;
    private final MongoTemplate mongo;

    public DemoAccountBootstrap(AccountRepository accounts, MongoTemplate mongo) {
        this.accounts = accounts;
        this.mongo = mongo;
    }

    @Override
    public void run(ApplicationArguments args) {
        normalizeDecimal128Values("accounts", "availableBalance", "heldBalance");
        normalizeDecimal128Values("payments", "amount");
        normalizeDecimal128Values("ledger_entries", "amount");
        seed("buyer-1", new BigDecimal("1000.00"));
        seed("merchant-1", new BigDecimal("0.00"));
    }

    private void normalizeDecimal128Values(String collection, String... fields) {
        Document filter = new Document("$or", Arrays.stream(fields)
                .map(field -> new Document(field, new Document("$type", "string")))
                .toList());
        Document set = new Document();
        for (String field : fields) set.append(field, new Document("$toDecimal", "$" + field));
        mongo.getCollection(collection).updateMany(filter, List.of(new Document("$set", set)));
    }

    private void seed(String accountNumber, BigDecimal available) {
        if (accounts.findByMerchantIdAndAccountNumberAndCurrency("demo-shop", accountNumber, "USD").isEmpty()) {
            accounts.insert(new Account(UUID.randomUUID().toString(), "demo-shop", accountNumber,
                    "USD", available, new BigDecimal("0.00"), Instant.now()));
        }
    }
}
