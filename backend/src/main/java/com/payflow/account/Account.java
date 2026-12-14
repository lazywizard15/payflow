package com.payflow.account;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("accounts")
@CompoundIndex(name = "unique_merchant_account_currency",
        def = "{'merchantId':1,'accountNumber':1,'currency':1}", unique = true)
public record Account(
        @Id String id,
        String merchantId,
        String accountNumber,
        String currency,
        @Field(targetType = FieldType.DECIMAL128)
        BigDecimal availableBalance,
        @Field(targetType = FieldType.DECIMAL128)
        BigDecimal heldBalance,
        Instant updatedAt
) {}
