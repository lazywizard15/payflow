package com.payflow.account;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotBlank @Size(max = 50) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]*") String accountNumber,
        @NotBlank @Pattern(regexp = "USD") String currency,
        @NotNull @DecimalMin(value = "0.00", inclusive = true) @Digits(integer = 12, fraction = 2)
        BigDecimal initialBalance
) {}
