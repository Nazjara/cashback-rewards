package com.nazjara.cashbackrewards.refund.service;

import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dao.RewardsBalanceRepository;
import com.nazjara.cashbackrewards.earning.model.RewardsBalance;
import com.nazjara.cashbackrewards.refund.RefundReversalStatus;
import com.nazjara.cashbackrewards.refund.calculator.RefundClawbackCalculator;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;
import com.nazjara.cashbackrewards.refund.dto.RefundRequest;
import com.nazjara.cashbackrewards.refund.dto.RefundResult;
import com.nazjara.cashbackrewards.refund.exception.RefundOwnershipMismatchException;
import com.nazjara.cashbackrewards.refund.model.RefundReversal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Slf4j
public class CashbackReversalService {

  private static final int MONEY_SCALE = 2;
  private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

  private final CashbackEntryRepository cashbackEntryRepository;
  private final RewardsBalanceRepository rewardsBalanceRepository;
  private final RefundReversalRepository refundReversalRepository;
  private final Clock clock;
  private final TransactionTemplate requiresNewTransactionTemplate;

  public CashbackReversalService(CashbackEntryRepository cashbackEntryRepository,
                                  RewardsBalanceRepository rewardsBalanceRepository,
                                  RefundReversalRepository refundReversalRepository,
                                  Clock clock,
                                  PlatformTransactionManager transactionManager) {
    this.cashbackEntryRepository = cashbackEntryRepository;
    this.rewardsBalanceRepository = rewardsBalanceRepository;
    this.refundReversalRepository = refundReversalRepository;
    this.clock = clock;
    this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
    this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  /**
   * Reverses (claws back) cashback for a purchase refund against the amount originally credited
   * by {@code CashbackEarningService.earn}: proportionally for a partial refund, exactly for the
   * closing refund, capped at the credited amount for an over-refund. Idempotent per
   * {@code refundEventId}; a refund for a purchase with no matching earning is a no-op.
   *
   * @param request the refund details to reverse cashback for
   * @return the clawed-back amount (possibly zero), the resulting rewards balance, and the outcome status
   */
  @Transactional
  public RefundResult reverse(RefundRequest request) {
    var existingReversal = refundReversalRepository.findByRefundEventId(request.refundEventId());
    if (existingReversal.isPresent()) {
      log.info("Refund {} already processed; returning existing result", request.refundEventId());
      var existing = existingReversal.get();
      return toResult(existing, currentBalance(existing.getCustomerId(), existing.getMerchantId()));
    }

    var entry = cashbackEntryRepository.findByPurchaseId(request.purchaseId());
    if (entry.isEmpty()) {
      return applyNoEarningReversal(request);
    }

    var cashbackEntry = entry.get();
    var customerId = cashbackEntry.getCustomerId();
    var merchantId = cashbackEntry.getMerchantId();

    if (!customerId.equals(request.customerId()) || !merchantId.equals(request.merchantId())) {
      throw new RefundOwnershipMismatchException(
          "No cashback entry found for purchase %s owned by customer %d, merchant %d"
              .formatted(request.purchaseId(), request.customerId(), request.merchantId()));
    }

    var balance = rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(customerId, merchantId)
        .orElseThrow(() -> new IllegalStateException(
            "Rewards balance missing for customer %d, merchant %d despite an existing cashback entry"
                .formatted(customerId, merchantId)));

    var afterLockCheck = refundReversalRepository.findByRefundEventId(request.refundEventId());
    if (afterLockCheck.isPresent()) {
      log.info("Refund {} already processed by a concurrent request; returning existing result", request.refundEventId());
      return toResult(afterLockCheck.get(), balance.getBalance());
    }

    var refundedSoFar = refundReversalRepository.sumRefundAmount(request.purchaseId());
    var clawedBackSoFar = refundReversalRepository.sumClawbackAmount(request.purchaseId());
    var clawback = RefundClawbackCalculator.calculate(cashbackEntry.getAmount(), cashbackEntry.getPurchaseAmount(),
        request.refundAmount(), refundedSoFar, clawedBackSoFar);

    balance.debit(clawback.clawbackAmount());
    rewardsBalanceRepository.save(balance);

    var reversal = RefundReversal.builder()
        .refundEventId(request.refundEventId())
        .purchaseId(request.purchaseId())
        .customerId(customerId)
        .merchantId(merchantId)
        .refundAmount(request.refundAmount())
        .clawbackAmount(clawback.clawbackAmount())
        .status(clawback.status())
        .reversedAt(clock.instant())
        .build();
    refundReversalRepository.save(reversal);

    if (clawback.status() == RefundReversalStatus.OVER_REFUND) {
      log.warn("Refund {} for purchase {} pushes cumulative refunds past the purchase amount; clawback capped at {}",
          request.refundEventId(), request.purchaseId(), cashbackEntry.getAmount());
    }

    log.info("Refund {} clawed back {} cashback from customer {} for purchase {}",
        request.refundEventId(), clawback.clawbackAmount(), customerId, request.purchaseId());
    return toResult(reversal, balance.getBalance());
  }

  private RefundResult applyNoEarningReversal(RefundRequest request) {
    var reversal = RefundReversal.builder()
        .refundEventId(request.refundEventId())
        .purchaseId(request.purchaseId())
        .customerId(request.customerId())
        .merchantId(request.merchantId())
        .refundAmount(request.refundAmount())
        .clawbackAmount(ZERO_AMOUNT)
        .status(RefundReversalStatus.NO_EARNING)
        .reversedAt(clock.instant())
        .build();

    var saved = saveReversalIdempotently(reversal);
    log.info("No cashback entry for purchase {}; refund {} recorded as a no-op", request.purchaseId(), request.refundEventId());
    return toResult(saved, currentBalance(request.customerId(), request.merchantId()));
  }

  private RefundReversal saveReversalIdempotently(RefundReversal reversal) {
    try {
      return requiresNewTransactionTemplate.execute(_ -> refundReversalRepository.saveAndFlush(reversal));
    } catch (DataIntegrityViolationException concurrentReversal) {
      log.debug("Concurrent refund reversal for refundEventId {}; falling back to existing row", reversal.getRefundEventId());
      return refundReversalRepository.findByRefundEventId(reversal.getRefundEventId())
          .orElseThrow(() -> new IllegalStateException(
              "Refund reversal missing for refundEventId %s after concurrent-insert conflict".formatted(reversal.getRefundEventId())));
    }
  }

  private BigDecimal currentBalance(Long customerId, Long merchantId) {
    return rewardsBalanceRepository.findByCustomerIdAndMerchantId(customerId, merchantId)
        .map(RewardsBalance::getBalance)
        .orElse(ZERO_AMOUNT);
  }

  private RefundResult toResult(RefundReversal reversal, BigDecimal balance) {
    return new RefundResult(reversal.getRefundEventId(), reversal.getClawbackAmount(), balance, reversal.getStatus());
  }
}
