package com.payflow.payment;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentRepository extends MongoRepository<Payment, String> {
    Optional<Payment> findByMerchantIdAndIdempotencyKey(String merchantId, String idempotencyKey);

    Optional<Payment> findByIdAndMerchantId(String id, String merchantId);

    Page<Payment> findByMerchantId(String merchantId, Pageable pageable);
}
