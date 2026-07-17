package com.nazjara.cashbackrewards.refund;

import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackRequest;
import com.nazjara.cashbackrewards.earning.service.CashbackEarningService;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;
import com.nazjara.cashbackrewards.refund.dao.RefundReversalRepository;
import com.nazjara.cashbackrewards.refund.dto.RefundRequest;
import com.nazjara.cashbackrewards.refund.service.CashbackReversalService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CashbackReversalServiceConcurrencyTest {

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigService configService;

  @Autowired
  private CashbackEarningService earningService;

  @Autowired
  private CashbackReversalService reversalService;

  @Autowired
  private CashbackEntryRepository cashbackEntryRepository;

  @Autowired
  private RefundReversalRepository refundReversalRepository;

  @Test
  void concurrentEarnsAndAReversalNeverExceedTheMonthlyCap() throws InterruptedException {
    var merchant = merchantRepository.findAll().get(2);
    configService.createOrUpdateConfig(merchant.getId(),
        new MerchantCashbackConfigRequest(new BigDecimal("10"), new BigDecimal("100.00"), new BigDecimal("5.00"), "admin"));
    var purchaseTime = Instant.now();
    earningService.earn(new EarnCashbackRequest("reversal-concurrent-seed", 9301L, merchant.getId(), new BigDecimal("100.00"), purchaseTime));

    var executor = Executors.newFixedThreadPool(6);
    var readyLatch = new CountDownLatch(6);
    var startLatch = new CountDownLatch(1);
    var reversalClawback = new AtomicReference<BigDecimal>();

    Runnable earn = () -> {
      readyLatch.countDown();
      try {
        startLatch.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      var purchaseId = "reversal-concurrent-" + Thread.currentThread().threadId();
      earningService.earn(new EarnCashbackRequest(purchaseId, 9301L, merchant.getId(), new BigDecimal("100.00"), purchaseTime));
    };
    Runnable reverse = () -> {
      readyLatch.countDown();
      try {
        startLatch.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      var result = reversalService.reverse(new RefundRequest(
          "reversal-concurrent-refund", "reversal-concurrent-seed", 9301L, merchant.getId(), new BigDecimal("100.00")));
      reversalClawback.set(result.clawbackAmount());
    };

    for (var i = 0; i < 5; i++) {
      executor.submit(earn);
    }
    executor.submit(reverse);
    readyLatch.await();
    startLatch.countDown();
    executor.shutdown();
    executor.awaitTermination(5, TimeUnit.SECONDS);

    var yearMonth = YearMonth.from(purchaseTime.atZone(ZoneOffset.UTC));
    var monthStart = yearMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var monthEnd = yearMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var accumulated = cashbackEntryRepository.sumCreditedAmount(9301L, merchant.getId(), monthStart, monthEnd);
    var reversed = refundReversalRepository.sumReversedAmountForMonth(9301L, merchant.getId(), monthStart, monthEnd);
    var netTotal = accumulated.subtract(reversed);

    assertThat(reversalClawback.get()).isEqualByComparingTo("5.00");
    assertThat(netTotal).isLessThanOrEqualTo(new BigDecimal("5.00"));
  }
}
