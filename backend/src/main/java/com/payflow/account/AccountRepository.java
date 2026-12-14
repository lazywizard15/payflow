package com.payflow.account;

import java.util.Optional;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AccountRepository extends MongoRepository<Account, String> {
    Optional<Account> findByMerchantIdAndAccountNumberAndCurrency(
            String merchantId, String accountNumber, String currency);

    List<Account> findByMerchantIdOrderByAccountNumberAsc(String merchantId);
}
