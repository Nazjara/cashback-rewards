package com.nazjara.cashbackrewards.earning;

import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dao.RewardsBalanceRepository;
import com.nazjara.cashbackrewards.earning.model.CashbackEntry;
import com.nazjara.cashbackrewards.earning.model.RewardsBalance;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class CashbackEarningRepositoryTest {

  @Autowired
  private CashbackEntryRepository cashbackEntryRepository;

  @Autowired
  private RewardsBalanceRepository rewardsBalanceRepository;

  @Test
  void rejectsDuplicatePurchaseIdAtDatabaseLevel() {
    var first = CashbackEntry.builder()
        .purchaseId("purchase-1").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("100.00")).amount(new BigDecimal("1.50"))
        .earnedAt(Instant.parse("2026-07-08T00:00:00Z")).build();
    cashbackEntryRepository.saveAndFlush(first);
    var duplicate = CashbackEntry.builder()
        .purchaseId("purchase-1").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("50.00")).amount(new BigDecimal("0.75"))
        .earnedAt(Instant.parse("2026-07-08T01:00:00Z")).build();

    assertThatThrownBy(() -> cashbackEntryRepository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void sumsCreditedAmountWithinMonthWindowOnly() {
    cashbackEntryRepository.saveAndFlush(CashbackEntry.builder()
        .purchaseId("p1").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("100.00")).amount(new BigDecimal("1.00"))
        .earnedAt(Instant.parse("2026-01-31T23:59:59.999Z")).build());
    cashbackEntryRepository.saveAndFlush(CashbackEntry.builder()
        .purchaseId("p2").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("100.00")).amount(new BigDecimal("2.00"))
        .earnedAt(Instant.parse("2026-02-01T00:00:00Z")).build());

    var februarySum = cashbackEntryRepository.sumCreditedAmount(1L, 1L,
        Instant.parse("2026-02-01T00:00:00Z"), Instant.parse("2026-03-01T00:00:00Z"));

    assertThat(februarySum).isEqualByComparingTo("2.00");
  }

  @Test
  void sumsToZeroWhenNoEntriesExistInWindow() {
    var sum = cashbackEntryRepository.sumCreditedAmount(1L, 1L,
        Instant.parse("2026-02-01T00:00:00Z"), Instant.parse("2026-03-01T00:00:00Z"));

    assertThat(sum).isEqualByComparingTo("0");
  }

  @Test
  void findsBalanceByCustomerAndMerchant() {
    rewardsBalanceRepository.saveAndFlush(RewardsBalance.builder()
        .customerId(1L).merchantId(1L).balance(new BigDecimal("5.00")).build());

    var found = rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L);

    assertThat(found).isPresent();
    assertThat(found.get().getBalance()).isEqualByComparingTo("5.00");
  }

  @Test
  void rejectsDuplicateBalanceRowForSameCustomerAndMerchant() {
    rewardsBalanceRepository.saveAndFlush(RewardsBalance.builder()
        .customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build());
    var duplicate = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();

    assertThatThrownBy(() -> rewardsBalanceRepository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void creditAddsToExistingBalance() {
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("5.00")).build();

    balance.credit(new BigDecimal("1.50"));

    assertThat(balance.getBalance()).isEqualByComparingTo("6.50");
  }
}
