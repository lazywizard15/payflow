package com.payflow.ledger;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface LedgerRepository extends MongoRepository<LedgerEntry, String> {
    List<LedgerEntry> findByPaymentId(String paymentId);
}
