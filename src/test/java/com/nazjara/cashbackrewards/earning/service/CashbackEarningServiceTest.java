package com.nazjara.cashbackrewards.earning.service;

import com.nazjara.cashbackrewards.cashbackconfig.ConfigStatus;
import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import com.nazjara.cashbackrewards.earning.CashbackEarningProperties;
import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dao.RewardsBalanceRepository;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackRequest;
import com.nazjara.cashbackrewards.earning.exception.InvalidPurchaseAmountException;
import com.nazjara.cashbackrewards.earning.model.CashbackEntry;
import com.nazjara.cashbackrewards.earning.model.RewardsBalance;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashbackEarningServiceTest {

  private static final Instant PURCHASE_TIME = Instant.parse("2026-07-08T12:00:00Z");
  private static final Instant MONTH_START = Instant.parse("2026-07-01T00:00:00Z");
  private static final Instant MONTH_END = Instant.parse("2026-08-01T00:00:00Z");

  @Mock
  private MerchantCashbackConfigRepository configRepository;

  @Mock
  private CashbackEntryRepository cashbackEntryRepository;

  @Mock
  private RewardsBalanceRepository rewardsBalanceRepository;

  @Mock
  private RefundReversalRepository refundReversalRepository;

  @Mock
  private PlatformTransactionManager transactionManager;

  private CashbackEarningService service;

  @BeforeEach
  void setUp() {
    var properties = new CashbackEarningProperties();
    service = new CashbackEarningService(configRepository, cashbackEntryRepository, rewardsBalanceRepository, refundReversalRepository, properties, transactionManager);
  }

  private MerchantCashbackConfig activeConfig(BigDecimal rate, BigDecimal perTransactionCap, BigDecimal monthlyCap) {
    return MerchantCashbackConfig.builder()
        .rate(rate).perTransactionCap(perTransactionCap).monthlyCap(monthlyCap).status(ConfigStatus.ACTIVE).build();
  }

  @Test
  void creditsUncappedCashbackAndGrowsExistingBalance() {
    var request = new EarnCashbackRequest("p-1", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("5.00")).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("50.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("1.50");
    assertThat(result.balance()).isEqualByComparingTo("6.50");
  }

  @Test
  void clipsCreditedCashbackToPerTransactionCap() {
    var request = new EarnCashbackRequest("p-2", 1L, 1L, new BigDecimal("300.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.05"), new BigDecimal("10.00"), new BigDecimal("50.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-2")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("10.00");
  }

  @Test
  void clipsCreditedCashbackToRemainingMonthlyHeadroom() {
    var request = new EarnCashbackRequest("p-3", 1L, 1L, new BigDecimal("200.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("2.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-3")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(new BigDecimal("1.50"));
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("0.50");
  }

  @Test
  void noConfigCreditsZeroAndWritesNoLedgerEntry() {
    var request = new EarnCashbackRequest("p-4", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME)).thenReturn(Optional.empty());
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L)).thenReturn(Optional.empty());

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("0.00");
    assertThat(result.balance()).isEqualByComparingTo("0.00");
    verify(cashbackEntryRepository, never()).save(any());
  }

  @Test
  void deactivatedConfigCreditsZeroAndWritesNoLedgerEntry() {
    var request = new EarnCashbackRequest("p-5", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    var deactivated = MerchantCashbackConfig.builder()
        .rate(new BigDecimal("0.02")).perTransactionCap(new BigDecimal("50.00")).monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.DEACTIVATED).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME)).thenReturn(Optional.of(deactivated));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L)).thenReturn(Optional.empty());

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("0.00");
    verify(cashbackEntryRepository, never()).save(any());
  }

  @Test
  void zeroRateConfigCreditsZeroButStillWritesLedgerEntry() {
    var request = new EarnCashbackRequest("p-6", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(BigDecimal.ZERO, new BigDecimal("50.00"), new BigDecimal("50.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-6")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("0.00");
    verify(cashbackEntryRepository).save(any(CashbackEntry.class));
  }

  @Test
  void rejectsNonPositivePurchaseAmount() {
    var request = new EarnCashbackRequest("p-7", 1L, 1L, new BigDecimal("0.00"), PURCHASE_TIME);

    assertThatThrownBy(() -> service.earn(request)).isInstanceOf(InvalidPurchaseAmountException.class);
  }

  @Test
  void rejectsPurchaseAmountAboveConfiguredMaximum() {
    var properties = new CashbackEarningProperties();
    properties.setMaxPurchaseAmount(new BigDecimal("1000.00"));
    service = new CashbackEarningService(configRepository, cashbackEntryRepository, rewardsBalanceRepository, refundReversalRepository, properties, transactionManager);
    var request = new EarnCashbackRequest("p-8", 1L, 1L, new BigDecimal("1000.01"), PURCHASE_TIME);

    assertThatThrownBy(() -> service.earn(request)).isInstanceOf(InvalidPurchaseAmountException.class);
  }

  @Test
  void savesLedgerEntryAssociatedWithThePurchaseAndCountingTowardMonthlyAccumulation() {
    var request = new EarnCashbackRequest("p-9", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("50.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-9")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(BigDecimal.ZERO);
    var entryCaptor = ArgumentCaptor.forClass(CashbackEntry.class);

    service.earn(request);

    verify(cashbackEntryRepository).save(entryCaptor.capture());
    var savedEntry = entryCaptor.getValue();
    assertThat(savedEntry.getPurchaseId()).isEqualTo("p-9");
    assertThat(savedEntry.getCustomerId()).isEqualTo(1L);
    assertThat(savedEntry.getMerchantId()).isEqualTo(1L);
    assertThat(savedEntry.getPurchaseAmount()).isEqualByComparingTo("100.00");
    assertThat(savedEntry.getAmount()).isEqualByComparingTo("1.50");
    assertThat(savedEntry.getEarnedAt()).isEqualTo(PURCHASE_TIME);
  }

  @Test
  void duplicatePurchaseIdReturnsExistingCreditWithoutRecreditingBalance() {
    var request = new EarnCashbackRequest("p-10", 1L, 1L, new BigDecimal("100.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.50")).build();
    var existingEntry = CashbackEntry.builder()
        .purchaseId("p-10").customerId(1L).merchantId(1L)
        .purchaseAmount(new BigDecimal("100.00")).amount(new BigDecimal("1.50")).earnedAt(PURCHASE_TIME).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("50.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-10")).thenReturn(Optional.of(existingEntry));

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("1.50");
    assertThat(result.balance()).isEqualByComparingTo("1.50");
    verify(cashbackEntryRepository, never()).save(any());
    verify(rewardsBalanceRepository, never()).save(any());
  }

  @Test
  void netsReversedCashbackWhenComputingMonthlyHeadroom() {
    var request = new EarnCashbackRequest("p-11", 1L, 1L, new BigDecimal("200.00"), PURCHASE_TIME);
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(BigDecimal.ZERO).build();
    when(configRepository.findEffectiveConfig(1L, PURCHASE_TIME))
        .thenReturn(Optional.of(activeConfig(new BigDecimal("0.015"), new BigDecimal("50.00"), new BigDecimal("2.00"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(cashbackEntryRepository.findByPurchaseId("p-11")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.sumCreditedAmount(1L, 1L, MONTH_START, MONTH_END)).thenReturn(new BigDecimal("2.00"));
    when(refundReversalRepository.sumReversedAmountForMonth(1L, 1L, MONTH_START, MONTH_END)).thenReturn(new BigDecimal("1.50"));

    var result = service.earn(request);

    assertThat(result.creditedAmount()).isEqualByComparingTo("1.50");
  }
}
