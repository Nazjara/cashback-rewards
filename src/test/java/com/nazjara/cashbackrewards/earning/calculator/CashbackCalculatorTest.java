package com.nazjara.cashbackrewards.earning.calculator;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CashbackCalculatorTest {

  @Test
  void calculatesUncappedCashback() {
    var result = CashbackCalculator.calculate(new BigDecimal("100.00"), new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("50.00"));

    assertThat(result).isEqualByComparingTo("1.50");
  }

  @Test
  void roundsFractionalCashbackHalfUp() {
    var result = CashbackCalculator.calculate(new BigDecimal("33.33"), new BigDecimal("0.01"), new BigDecimal("50.00"), new BigDecimal("50.00"));

    assertThat(result).isEqualByComparingTo("0.33");
  }

  @Test
  void clipsCashbackAbovePerTransactionCap() {
    var result = CashbackCalculator.calculate(new BigDecimal("300.00"), new BigDecimal("0.05"), new BigDecimal("10.00"), new BigDecimal("50.00"));

    assertThat(result).isEqualByComparingTo("10.00");
  }

  @Test
  void clipsCashbackToRemainingMonthlyHeadroom() {
    var result = CashbackCalculator.calculate(new BigDecimal("200.00"), new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("2.00"));

    assertThat(result).isEqualByComparingTo("2.00");
  }

  @Test
  void appliesTheTighterOfBothCaps() {
    var result = CashbackCalculator.calculate(new BigDecimal("200.00"), new BigDecimal("0.015"), new BigDecimal("1.50"), new BigDecimal("2.00"));

    assertThat(result).isEqualByComparingTo("1.50");
  }

  @Test
  void zeroRateYieldsZeroCashback() {
    var result = CashbackCalculator.calculate(new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("50.00"), new BigDecimal("50.00"));

    assertThat(result).isEqualByComparingTo("0.00");
  }

  @Test
  void flooredAtZeroWhenMonthlyHeadroomIsNegative() {
    var result = CashbackCalculator.calculate(new BigDecimal("100.00"), new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("-5.00"));

    assertThat(result).isEqualByComparingTo("0.00");
  }
}
