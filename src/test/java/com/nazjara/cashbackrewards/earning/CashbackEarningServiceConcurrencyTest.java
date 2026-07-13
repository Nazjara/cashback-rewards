package com.nazjara.cashbackrewards.earning;

import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.earning.dao.CashbackEntryRepository;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackRequest;
import com.nazjara.cashbackrewards.earning.service.CashbackEarningService;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CashbackEarningServiceConcurrencyTest {

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigService configService;

  @Autowired
  private CashbackEarningService earningService;

  @Autowired
  private CashbackEntryRepository cashbackEntryRepository;

  @Test
  void concurrentPurchasesNeverExceedTheMonthlyCap() throws InterruptedException {
    var merchant = merchantRepository.findAll().get(2);
    configService.createOrUpdateConfig(merchant.getId(),
        new MerchantCashbackConfigRequest(new BigDecimal("10"), new BigDecimal("100.00"), new BigDecimal("5.00"), "admin"));
    var purchaseTime = Instant.now();
    var executor = Executors.newFixedThreadPool(5);
    var readyLatch = new CountDownLatch(5);
    var startLatch = new CountDownLatch(1);

    Runnable purchase = () -> {
      readyLatch.countDown();
      try {
        startLatch.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      var purchaseId = "concurrent-" + Thread.currentThread().threadId();
      earningService.earn(new EarnCashbackRequest(purchaseId, 9101L, merchant.getId(), new BigDecimal("100.00"), purchaseTime));
    };

    for (var i = 0; i < 5; i++) {
      executor.submit(purchase);
    }
    readyLatch.await();
    startLatch.countDown();
    executor.shutdown();
    executor.awaitTermination(5, TimeUnit.SECONDS);

    var yearMonth = YearMonth.from(purchaseTime.atZone(ZoneOffset.UTC));
    var monthStart = yearMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var monthEnd = yearMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    var totalCredited = cashbackEntryRepository.sumCreditedAmount(9101L, merchant.getId(), monthStart, monthEnd);
    assertThat(totalCredited).isEqualByComparingTo("5.00");
  }
}
