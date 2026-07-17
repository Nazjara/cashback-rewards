package com.nazjara.cashbackrewards.refund.calculator;

import com.nazjara.cashbackrewards.refund.RefundReversalStatus;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RefundClawbackCalculatorTest {

  @Test
  void calculatesProportionalClawbackForAPartialRefund() {
    var result = RefundClawbackCalculator.calculate(
        new BigDecimal("1.50"), new BigDecimal("100.00"), new BigDecimal("25.00"), BigDecimal.ZERO, BigDecimal.ZERO);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.38");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.APPLIED);
  }

  @Test
  void trueUpOnTheClosingPartialMakesCumulativeClawbackExact() {
    var first = RefundClawbackCalculator.calculate(
        new BigDecimal("1.00"), new BigDecimal("3.00"), new BigDecimal("1.00"), BigDecimal.ZERO, BigDecimal.ZERO);
    var second = RefundClawbackCalculator.calculate(
        new BigDecimal("1.00"), new BigDecimal("3.00"), new BigDecimal("1.00"), new BigDecimal("1.00"), first.clawbackAmount());
    var third = RefundClawbackCalculator.calculate(
        new BigDecimal("1.00"), new BigDecimal("3.00"), new BigDecimal("1.00"),
        new BigDecimal("2.00"), first.clawbackAmount().add(second.clawbackAmount()));

    assertThat(first.clawbackAmount()).isEqualByComparingTo("0.33");
    assertThat(second.clawbackAmount()).isEqualByComparingTo("0.33");
    assertThat(third.clawbackAmount()).isEqualByComparingTo("0.34");
    assertThat(third.status()).isEqualTo(RefundReversalStatus.APPLIED);
    var total = first.clawbackAmount().add(second.clawbackAmount()).add(third.clawbackAmount());
    assertThat(total).isEqualByComparingTo("1.00");
  }

  @Test
  void singleRefundEqualToThePurchaseAmountClawsBackTheFullCreditedAmountInOneDebit() {
    var result = RefundClawbackCalculator.calculate(
        new BigDecimal("1.50"), new BigDecimal("100.00"), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("1.50");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.APPLIED);
  }

  @Test
  void basesClawbackOnTheCreditedAmountNotTheUncappedAmount() {
    var result = RefundClawbackCalculator.calculate(
        new BigDecimal("1.00"), new BigDecimal("100.00"), new BigDecimal("50.00"), BigDecimal.ZERO, BigDecimal.ZERO);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.50");
  }

  @Test
  void capsClawbackAtTheCreditedAmountAndFlagsOverRefund() {
    var closing = RefundClawbackCalculator.calculate(
        new BigDecimal("1.50"), new BigDecimal("100.00"), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);
    var overRefund = RefundClawbackCalculator.calculate(
        new BigDecimal("1.50"), new BigDecimal("100.00"), new BigDecimal("0.01"),
        new BigDecimal("100.00"), closing.clawbackAmount());

    assertThat(overRefund.clawbackAmount()).isEqualByComparingTo("0.00");
    assertThat(overRefund.status()).isEqualTo(RefundReversalStatus.OVER_REFUND);
  }
}
