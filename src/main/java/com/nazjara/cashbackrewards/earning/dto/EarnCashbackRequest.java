package com.nazjara.cashbackrewards.earning.dto;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EarnCashbackRequest(
    @NotBlank String purchaseId,
    @NotNull Long customerId,
    @NotNull Long merchantId,
    @NotNull BigDecimal amount,
    @NotNull Instant purchaseTimestamp) {
}
