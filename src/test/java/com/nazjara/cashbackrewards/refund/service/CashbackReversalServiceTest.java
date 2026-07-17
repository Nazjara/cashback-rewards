package com.nazjara.cashbackrewards.refund.service;

import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dao.RewardsBalanceRepository;
import com.nazjara.cashbackrewards.earning.model.CashbackEntry;
import com.nazjara.cashbackrewards.earning.model.RewardsBalance;
import com.nazjara.cashbackrewards.refund.RefundReversalStatus;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;
import com.nazjara.cashbackrewards.refund.dto.RefundRequest;
import com.nazjara.cashbackrewards.refund.exception.RefundOwnershipMismatchException;
import com.nazjara.cashbackrewards.refund.model.RefundReversal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashbackReversalServiceTest {

  private static final Instant REVERSED_AT = Instant.parse("2026-07-14T12:00:00Z");

  @Mock
  private CashbackEntryRepository cashbackEntryRepository;

  @Mock
  private RewardsBalanceRepository rewardsBalanceRepository;

  @Mock
  private RefundReversalRepository refundReversalRepository;

  @Mock
  private PlatformTransactionManager transactionManager;

  private CashbackReversalService service;

  @BeforeEach
  void setUp() {
    var clock = Clock.fixed(REVERSED_AT, ZoneOffset.UTC);
    service = new CashbackReversalService(cashbackEntryRepository, rewardsBalanceRepository, refundReversalRepository, clock, transactionManager);
  }

  private CashbackEntry cashbackEntry(BigDecimal purchaseAmount, BigDecimal creditedAmount) {
    return CashbackEntry.builder()
        .purchaseId("p-1").customerId(1L).merchantId(1L)
        .purchaseAmount(purchaseAmount).amount(creditedAmount).earnedAt(Instant.parse("2026-07-01T00:00:00Z")).build();
  }

  @Test
  void fullRefundDebitsTheEntireCreditedAmount() {
    var request = new RefundRequest("r-1", "p-1", 1L, 1L, new BigDecimal("100.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.50")).build();
    when(refundReversalRepository.findByRefundEventId("r-1")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(refundReversalRepository.sumRefundAmount("p-1")).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumClawbackAmount("p-1")).thenReturn(BigDecimal.ZERO);

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("1.50");
    assertThat(result.balance()).isEqualByComparingTo("0.00");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.APPLIED);
  }

  @Test
  void partialRefundDebitsProportionalClawback() {
    var request = new RefundRequest("r-2", "p-1", 1L, 1L, new BigDecimal("25.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.50")).build();
    when(refundReversalRepository.findByRefundEventId("r-2")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(refundReversalRepository.sumRefundAmount("p-1")).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumClawbackAmount("p-1")).thenReturn(BigDecimal.ZERO);

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.38");
    assertThat(result.balance()).isEqualByComparingTo("1.12");
  }

  @Test
  void allowsBalanceToGoNegativeWhenClawbackExceedsIt() {
    var request = new RefundRequest("r-3", "p-1", 1L, 1L, new BigDecimal("100.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("0.50")).build();
    when(refundReversalRepository.findByRefundEventId("r-3")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(refundReversalRepository.sumRefundAmount("p-1")).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumClawbackAmount("p-1")).thenReturn(BigDecimal.ZERO);

    var result = service.reverse(request);

    assertThat(result.balance()).isEqualByComparingTo("-1.00");
  }

  @Test
  void duplicateRefundEventIdReturnsExistingResultWithoutReprocessing() {
    var request = new RefundRequest("r-4", "p-1", 1L, 1L, new BigDecimal("25.00"));
    var existing = RefundReversal.builder()
        .refundEventId("r-4").purchaseId("p-1").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.38"))
        .status(RefundReversalStatus.APPLIED).reversedAt(REVERSED_AT).build();
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.12")).build();
    when(refundReversalRepository.findByRefundEventId("r-4")).thenReturn(Optional.of(existing));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L)).thenReturn(Optional.of(balance));

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.38");
    verify(cashbackEntryRepository, never()).findByPurchaseId(any());
    verify(rewardsBalanceRepository, never()).save(any());
    verify(refundReversalRepository, never()).save(any());
  }

  @Test
  void refundForPurchaseWithNoEarningIsANoOpWithZeroClawback() {
    var request = new RefundRequest("r-5", "p-missing", 1L, 1L, new BigDecimal("25.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("5.00")).build();
    when(refundReversalRepository.findByRefundEventId("r-5")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-missing")).thenReturn(Optional.empty());
    when(refundReversalRepository.saveAndFlush(any(RefundReversal.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L)).thenReturn(Optional.of(balance));

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.00");
    assertThat(result.balance()).isEqualByComparingTo("5.00");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.NO_EARNING);
    verify(rewardsBalanceRepository, never()).findByCustomerIdAndMerchantIdForUpdate(any(), any());
  }

  @Test
  void overRefundCapsClawbackAtCreditedAmountAndFlagsStatus() {
    var request = new RefundRequest("r-6", "p-1", 1L, 1L, new BigDecimal("0.01"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("0.00")).build();
    when(refundReversalRepository.findByRefundEventId("r-6")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(refundReversalRepository.sumRefundAmount("p-1")).thenReturn(new BigDecimal("100.00"));
    when(refundReversalRepository.sumClawbackAmount("p-1")).thenReturn(new BigDecimal("1.50"));

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.00");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.OVER_REFUND);
  }

  @Test
  void persistsReversalTraceableToTheRefundEventAndOriginatingPurchase() {
    var request = new RefundRequest("r-7", "p-1", 1L, 1L, new BigDecimal("25.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.50")).build();
    when(refundReversalRepository.findByRefundEventId("r-7")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));
    when(refundReversalRepository.sumRefundAmount("p-1")).thenReturn(BigDecimal.ZERO);
    when(refundReversalRepository.sumClawbackAmount("p-1")).thenReturn(BigDecimal.ZERO);
    var reversalCaptor = ArgumentCaptor.forClass(RefundReversal.class);

    service.reverse(request);

    verify(refundReversalRepository).save(reversalCaptor.capture());
    var saved = reversalCaptor.getValue();
    assertThat(saved.getRefundEventId()).isEqualTo("r-7");
    assertThat(saved.getPurchaseId()).isEqualTo("p-1");
    assertThat(saved.getClawbackAmount()).isEqualByComparingTo("0.38");
    assertThat(saved.getStatus()).isEqualTo(RefundReversalStatus.APPLIED);
    assertThat(saved.getReversedAt()).isEqualTo(REVERSED_AT);
  }

  @Test
  void rejectsRefundWhenRequestCustomerOrMerchantMismatchesTheCashbackEntry() {
    var request = new RefundRequest("r-8", "p-1", 999L, 888L, new BigDecimal("25.00"));
    when(refundReversalRepository.findByRefundEventId("r-8")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));

    assertThatThrownBy(() -> service.reverse(request))
        .isInstanceOf(RefundOwnershipMismatchException.class);

    verify(rewardsBalanceRepository, never()).findByCustomerIdAndMerchantIdForUpdate(anyLong(), anyLong());
    verify(refundReversalRepository, never()).save(any());
  }

  @Test
  void throwsIllegalStateWhenRewardsBalanceMissingDespiteExistingCashbackEntry() {
    var request = new RefundRequest("r-9", "p-1", 1L, 1L, new BigDecimal("25.00"));
    when(refundReversalRepository.findByRefundEventId("r-9")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.reverse(request))
        .isInstanceOf(IllegalStateException.class);

    verify(refundReversalRepository, never()).save(any());
  }

  @Test
  void returnsExistingResultWhenReversalCommittedByConcurrentRequestAfterLockAcquired() {
    var request = new RefundRequest("r-10", "p-1", 1L, 1L, new BigDecimal("25.00"));
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("1.12")).build();
    var existing = RefundReversal.builder()
        .refundEventId("r-10").purchaseId("p-1").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(new BigDecimal("0.38"))
        .status(RefundReversalStatus.APPLIED).reversedAt(REVERSED_AT).build();
    when(refundReversalRepository.findByRefundEventId("r-10")).thenReturn(Optional.empty()).thenReturn(Optional.of(existing));
    when(cashbackEntryRepository.findByPurchaseId("p-1")).thenReturn(Optional.of(cashbackEntry(new BigDecimal("100.00"), new BigDecimal("1.50"))));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(1L, 1L)).thenReturn(Optional.of(balance));

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.38");
    assertThat(result.balance()).isEqualByComparingTo("1.12");
    verify(refundReversalRepository, never()).save(any());
  }

  @Test
  void fallsBackToExistingRowWhenConcurrentNoEarningReversalInsertConflicts() {
    var request = new RefundRequest("r-11", "p-missing", 1L, 1L, new BigDecimal("25.00"));
    var existing = RefundReversal.builder()
        .refundEventId("r-11").purchaseId("p-missing").customerId(1L).merchantId(1L)
        .refundAmount(new BigDecimal("25.00")).clawbackAmount(BigDecimal.ZERO)
        .status(RefundReversalStatus.NO_EARNING).reversedAt(REVERSED_AT).build();
    var balance = RewardsBalance.builder().customerId(1L).merchantId(1L).balance(new BigDecimal("5.00")).build();
    when(refundReversalRepository.findByRefundEventId("r-11")).thenReturn(Optional.empty()).thenReturn(Optional.of(existing));
    when(cashbackEntryRepository.findByPurchaseId("p-missing")).thenReturn(Optional.empty());
    when(refundReversalRepository.saveAndFlush(any(RefundReversal.class))).thenThrow(new DataIntegrityViolationException("duplicate refund_event_id"));
    when(rewardsBalanceRepository.findByCustomerIdAndMerchantId(1L, 1L)).thenReturn(Optional.of(balance));

    var result = service.reverse(request);

    assertThat(result.clawbackAmount()).isEqualByComparingTo("0.00");
    assertThat(result.status()).isEqualTo(RefundReversalStatus.NO_EARNING);
  }

  @Test
  void throwsIllegalStateWhenConcurrentInsertConflictLeavesNoRowToFallBackTo() {
    var request = new RefundRequest("r-12", "p-missing", 1L, 1L, new BigDecimal("25.00"));
    when(refundReversalRepository.findByRefundEventId("r-12")).thenReturn(Optional.empty());
    when(cashbackEntryRepository.findByPurchaseId("p-missing")).thenReturn(Optional.empty());
    when(refundReversalRepository.saveAndFlush(any(RefundReversal.class))).thenThrow(new DataIntegrityViolationException("duplicate refund_event_id"));

    assertThatThrownBy(() -> service.reverse(request))
        .isInstanceOf(IllegalStateException.class);
  }
}
