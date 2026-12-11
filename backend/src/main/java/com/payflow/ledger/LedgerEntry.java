package com.payflow.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("ledger_entries")
public record LedgerEntry(
        @Id String id, String paymentId, String accountId, String direction,
        BigDecimal amount, String currency, Instant createdAt
) {}
