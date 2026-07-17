package com.nazjara.cashbackrewards.refund.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RefundRequest(
    @NotBlank String refundEventId,
    @NotBlank String purchaseId,
    @NotNull Long customerId,
    @NotNull Long merchantId,
    @NotNull @Positive BigDecimal refundAmount) {
}
