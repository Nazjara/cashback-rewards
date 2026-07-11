package com.nazjara.cashbackrewards.cashbackconfig.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MerchantCashbackConfigRequest(
    @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal ratePercent,
    @NotNull @DecimalMin("0.00") BigDecimal perTransactionCap,
    @NotNull @DecimalMin("0.00") BigDecimal monthlyCap,
    @NotBlank String actor) {
}
