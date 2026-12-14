package com.payflow.payment;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Document("payments")
@CompoundIndex(name = "unique_merchant_idempotency", def = "{'merchantId':1,'idempotencyKey':1}", unique = true)
public record Payment(
        @Id String id, String merchantId, String idempotencyKey, String requestFingerprint,
        String sourceAccount, String destinationAccount,
        @Field(targetType = FieldType.DECIMAL128) BigDecimal amount, String currency,
        String status, Instant createdAt, Instant updatedAt, Instant authorizedAt,
        Instant capturedAt, Instant settledAt
) {}
