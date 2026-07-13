package com.nazjara.cashbackrewards.earning.dto;

import java.math.BigDecimal;

public record EarnCashbackResponse(
    String purchaseId,
    BigDecimal creditedAmount,
    BigDecimal balance) {
}
