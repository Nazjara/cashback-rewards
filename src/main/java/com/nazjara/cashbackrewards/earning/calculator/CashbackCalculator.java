package com.nazjara.cashbackrewards.earning.calculator;

import java.math.BigDecimal;
import java.math.RoundingMode;

import lombok.experimental.UtilityClass;

@UtilityClass
public class CashbackCalculator {

  private static final int MONEY_SCALE = 2;
  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

  public BigDecimal calculate(BigDecimal purchaseAmount, BigDecimal rate, BigDecimal perTransactionCap, BigDecimal monthlyHeadroom) {
    var uncapped = purchaseAmount.multiply(rate).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    return uncapped.min(perTransactionCap).min(monthlyHeadroom).max(ZERO);
  }
}
