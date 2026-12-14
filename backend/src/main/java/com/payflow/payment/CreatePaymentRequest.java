package com.payflow.payment;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreatePaymentRequest(
        @NotBlank @Size(max = 64) String sourceAccount,
        @NotBlank @Size(max = 64) String destinationAccount,
        @NotNull @DecimalMin("0.01") @Digits(integer = 14, fraction = 2) BigDecimal amount,
        @NotBlank @Pattern(regexp = "USD") String currency
) {}
