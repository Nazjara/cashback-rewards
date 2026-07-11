package com.nazjara.cashbackrewards.cashbackconfig.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;

public record ReactivateConfigRequest(
    BigDecimal ratePercent,
    BigDecimal perTransactionCap,
    BigDecimal monthlyCap,
    @NotBlank String actor) {
}
