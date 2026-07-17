package com.nazjara.cashbackrewards.refund.calculator;

import com.nazjara.cashbackrewards.refund.RefundReversalStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;

import lombok.experimental.UtilityClass;

@UtilityClass
public class RefundClawbackCalculator {

  private static final int MONEY_SCALE = 2;

  public ClawbackResult calculate(BigDecimal creditedAmount, BigDecimal purchaseAmount, BigDecimal refundAmount,
                                   BigDecimal refundedSoFar, BigDecimal clawedBackSoFar) {
    var cumulativeRefund = refundedSoFar.add(refundAmount);

    if (cumulativeRefund.compareTo(purchaseAmount) >= 0) {
      var clawback = creditedAmount.subtract(clawedBackSoFar);
      var status = cumulativeRefund.compareTo(purchaseAmount) > 0 ?
          RefundReversalStatus.OVER_REFUND : RefundReversalStatus.APPLIED;
      return new ClawbackResult(clawback, status);
    }

    var clawback = creditedAmount.multiply(refundAmount).divide(purchaseAmount, MONEY_SCALE, RoundingMode.HALF_UP);
    return new ClawbackResult(clawback, RefundReversalStatus.APPLIED);
  }
}
