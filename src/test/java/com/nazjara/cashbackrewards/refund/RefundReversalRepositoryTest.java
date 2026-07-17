package com.nazjara.cashbackrewards.refund;

import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.model.CashbackEntry;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;
import com.nazjara.cashbackrewards.refund.model.RefundReversal;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class RefundReversalRepositoryTest {

  @Autowired
  private RefundReversalRepository refundReversalRepository;

  @Autowired
  private CashbackEntryRepository cashbackEntryRepository;

  @Test
  void rejectsDuplicateRefundEventIdAtDatabaseLevel() {
    var first = RefundReversal.builder()
        .refundEventId("refund-1").purchaseId("p1").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.38"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-07-14T00:00:00Z")).build();
    refundReversalRepository.saveAndFlush(first);
    var duplicate = RefundReversal.builder()
        .refundEventId("refund-1").purchaseId("p1").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("10.00")).clawbackAmount(new BigDecimal("0.15"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-07-14T01:00:00Z")).build();

    assertThatThrownBy(() -> refundReversalRepository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void sumsClawbackAmountAcrossReversalsForAPurchase() {
    refundReversalRepository.saveAndFlush(RefundReversal.builder()
        .refundEventId("refund-2a").purchaseId("p2").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.38"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-07-14T00:00:00Z")).build());
    refundReversalRepository.saveAndFlush(RefundReversal.builder()
        .refundEventId("refund-2b").purchaseId("p2").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.37"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-07-14T01:00:00Z")).build());

    var sum = refundReversalRepository.sumClawbackAmount("p2");

    assertThat(sum).isEqualByComparingTo("0.75");
  }

  @Test
  void sumsRefundAmountExcludingNoEarningReversals() {
    refundReversalRepository.saveAndFlush(RefundReversal.builder()
        .refundEventId("refund-3a").purchaseId("p3").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.38"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-07-14T00:00:00Z")).build());
    refundReversalRepository.saveAndFlush(RefundReversal.builder()
        .refundEventId("refund-3b").purchaseId("p3").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("10.00")).clawbackAmount(new BigDecimal("0.00"))
        .status(RefundReversalStatus.NO_EARNING).reversedAt(Instant.parse("2026-07-14T01:00:00Z")).build());

    var sum = refundReversalRepository.sumRefundAmount("p3");

    assertThat(sum).isEqualByComparingTo("25.00");
  }

  @Test
  void sumsReversedAmountForMonthAttributedToTheEarningsMonth() {
    cashbackEntryRepository.saveAndFlush(CashbackEntry.builder()
        .purchaseId("p4").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("100.00")).amount(new BigDecimal("1.50"))
        .earnedAt(Instant.parse("2026-01-31T23:59:59.999Z")).build());
    refundReversalRepository.saveAndFlush(RefundReversal.builder()
        .refundEventId("refund-4").purchaseId("p4").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("100.00")).clawbackAmount(new BigDecimal("1.50"))
        .status(RefundReversalStatus.APPLIED).reversedAt(Instant.parse("2026-02-01T00:00:00Z")).build());

    var januarySum = refundReversalRepository.sumReversedAmountForMonth(1L, 1L,
        Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"));
    var februarySum = refundReversalRepository.sumReversedAmountForMonth(1L, 1L,
        Instant.parse("2026-02-01T00:00:00Z"), Instant.parse("2026-03-01T00:00:00Z"));

    assertThat(januarySum).isEqualByComparingTo("1.50");
    assertThat(februarySum).isEqualByComparingTo("0");
  }

  @Test
  void sumsToZeroWhenNoReversalsExistForAPurchase() {
    var sum = refundReversalRepository.sumClawbackAmount("no-such-purchase");

    assertThat(sum).isEqualByComparingTo("0");
  }
}
