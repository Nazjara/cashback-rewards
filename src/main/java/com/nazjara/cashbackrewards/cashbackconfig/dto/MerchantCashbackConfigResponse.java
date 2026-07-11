package com.nazjara.cashbackrewards.cashbackconfig.dto;

import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

public record MerchantCashbackConfigResponse(
    Long merchantId,
    BigDecimal ratePercent,
    BigDecimal perTransactionCap,
    BigDecimal monthlyCap,
    String status,
    Instant effectiveFrom,
    String createdBy,
    Instant createdAt) {

  private static final BigDecimal PERCENT_MULTIPLIER = BigDecimal.valueOf(100);

  public static MerchantCashbackConfigResponse from(MerchantCashbackConfig config) {
    return new MerchantCashbackConfigResponse(
        config.getMerchant().getId(),
        config.getRate().multiply(PERCENT_MULTIPLIER).setScale(2, RoundingMode.HALF_UP),
        config.getPerTransactionCap(),
        config.getMonthlyCap(),
        config.getStatus().name(),
        config.getEffectiveFrom(),
        config.getCreatedBy(),
        config.getCreatedAt());
  }
}
