package com.nazjara.cashbackrewards.earning.service;

import com.nazjara.cashbackrewards.cashbackconfig.ConfigStatus;
import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.earning.CashbackEarningProperties;
import com.nazjara.cashbackrewards.earning.calculator.CashbackCalculator;
import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dao.RewardsBalanceRepository;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackRequest;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackResponse;
import com.nazjara.cashbackrewards.earning.exception.InvalidPurchaseAmountException;
import com.nazjara.cashbackrewards.earning.model.CashbackEntry;
import com.nazjara.cashbackrewards.earning.model.RewardsBalance;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneOffset;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Slf4j
public class CashbackEarningService {

  private static final int MONEY_SCALE = 2;
  private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

  private final MerchantCashbackConfigRepository configRepository;
  private final CashbackEntryRepository cashbackEntryRepository;
  private final RewardsBalanceRepository rewardsBalanceRepository;
  private final RefundReversalRepository refundReversalRepository;
  private final CashbackEarningProperties properties;
  private final TransactionTemplate requiresNewTransactionTemplate;

  public CashbackEarningService(MerchantCashbackConfigRepository configRepository,
                                 CashbackEntryRepository cashbackEntryRepository,
                                 RewardsBalanceRepository rewardsBalanceRepository,
                                 RefundReversalRepository refundReversalRepository,
                                 CashbackEarningProperties properties,
                                 PlatformTransactionManager transactionManager) {
    this.configRepository = configRepository;
    this.cashbackEntryRepository = cashbackEntryRepository;
    this.rewardsBalanceRepository = rewardsBalanceRepository;
    this.refundReversalRepository = refundReversalRepository;
    this.properties = properties;
    this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
    this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
  }

  /**
   * Earns cashback for a purchase against its merchant's effective configuration, bounded by the
   * per-transaction and monthly caps, and credits the customer's rewards balance. Idempotent per
   * {@code purchaseId}; never rejects a purchase with no active configuration.
   *
   * @param request the purchase details to earn cashback for
   * @return the credited amount (possibly zero) and the resulting balance
   * @throws InvalidPurchaseAmountException if the purchase amount is non-positive or exceeds the configured maximum
   */
  @Transactional
  public EarnCashbackResponse earn(EarnCashbackRequest request) {
    validatePurchaseAmount(request.amount());

    var activeConfig = configRepository.findEffectiveConfig(request.merchantId(), request.purchaseTimestamp())
        .filter(config -> config.getStatus() == ConfigStatus.ACTIVE);

    if (activeConfig.isEmpty()) {
      return noEarnResponse(request);
    }

    var effectiveConfig = activeConfig.get();
    var balance = lockOrCreateBalance(request.customerId(), request.merchantId());
    var existingEntry = cashbackEntryRepository.findByPurchaseId(request.purchaseId());

    if (existingEntry.isPresent()) {
      log.info("Purchase {} already earned cashback; returning existing result", request.purchaseId());
      return new EarnCashbackResponse(request.purchaseId(), existingEntry.get().getAmount(), balance.getBalance());
    }

    var yearMonth = YearMonth.from(request.purchaseTimestamp().atZone(ZoneOffset.UTC));
    var monthStart = yearMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var monthEnd = yearMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var accumulated = cashbackEntryRepository.sumCreditedAmount(request.customerId(), request.merchantId(), monthStart, monthEnd);
    var reversed = refundReversalRepository.sumReversedAmountForMonth(request.customerId(), request.merchantId(), monthStart, monthEnd);
    var monthlyHeadroom = effectiveConfig.getMonthlyCap().subtract(accumulated).add(reversed);

    var creditedAmount = CashbackCalculator.calculate(request.amount(), effectiveConfig.getRate(),
        effectiveConfig.getPerTransactionCap(), monthlyHeadroom);

    var entry = CashbackEntry.builder()
        .purchaseId(request.purchaseId())
        .customerId(request.customerId())
        .merchantId(request.merchantId())
        .purchaseAmount(request.amount())
        .amount(creditedAmount)
        .earnedAt(request.purchaseTimestamp())
        .build();
    cashbackEntryRepository.save(entry);

    balance.credit(creditedAmount);
    rewardsBalanceRepository.save(balance);

    log.info("Merchant {} credited {} cashback to customer {} for purchase {}",
        request.merchantId(), creditedAmount, request.customerId(), request.purchaseId());
    return new EarnCashbackResponse(request.purchaseId(), creditedAmount, balance.getBalance());
  }

  private EarnCashbackResponse noEarnResponse(EarnCashbackRequest request) {
    var currentBalance = rewardsBalanceRepository.findByCustomerIdAndMerchantId(request.customerId(), request.merchantId())
        .map(RewardsBalance::getBalance)
        .orElse(ZERO_AMOUNT);

    log.info("No active cashback config for merchant {}; purchase {} earns zero cashback", request.merchantId(), request.purchaseId());
    return new EarnCashbackResponse(request.purchaseId(), ZERO_AMOUNT, currentBalance);
  }

  private RewardsBalance lockOrCreateBalance(Long customerId, Long merchantId) {
    return rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(customerId, merchantId)
        .orElseGet(() -> createBalance(customerId, merchantId));
  }

  private RewardsBalance createBalance(Long customerId, Long merchantId) {
    try {
      requiresNewTransactionTemplate.executeWithoutResult(status -> rewardsBalanceRepository.saveAndFlush(RewardsBalance.builder()
          .customerId(customerId)
          .merchantId(merchantId)
          .balance(ZERO_AMOUNT)
          .build()));
    } catch (DataIntegrityViolationException concurrentCreation) {
      log.debug("Concurrent rewards balance creation for customer {}, merchant {}; falling back to locked read", customerId, merchantId);
    }

    return rewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate(customerId, merchantId)
        .orElseThrow(() -> new IllegalStateException(
            "Rewards balance missing for customer %d, merchant %d after creation attempt".formatted(customerId, merchantId)));
  }

  private void validatePurchaseAmount(BigDecimal amount) {
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidPurchaseAmountException("Purchase amount must be positive: " + amount);
    }
    if (amount.compareTo(properties.getMaxPurchaseAmount()) > 0) {
      throw new InvalidPurchaseAmountException("Purchase amount exceeds maximum allowed: " + amount);
    }
  }
}
