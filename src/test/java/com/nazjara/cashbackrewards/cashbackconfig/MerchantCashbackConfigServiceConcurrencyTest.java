package com.nazjara.cashbackrewards.cashbackconfig;

import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MerchantCashbackConfigServiceConcurrencyTest {

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigService service;

  @Autowired
  private MerchantCashbackConfigRepository configRepository;

  @Test
  void concurrentConfigWritesToSameMerchantSerializeToDistinctEffectiveRows() throws InterruptedException {
    var merchant = merchantRepository.findAll().getFirst();
    ExecutorService executor = Executors.newFixedThreadPool(2);
    var readyLatch = new CountDownLatch(2);
    var startLatch = new CountDownLatch(1);

    Runnable write = () -> {
      readyLatch.countDown();
      try {
        startLatch.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      service.createOrUpdateConfig(merchant.getId(),
          new MerchantCashbackConfigRequest(new BigDecimal("1.00"), new BigDecimal("5.00"), new BigDecimal("50.00"), "admin"));
    };

    executor.submit(write);
    executor.submit(write);
    readyLatch.await();
    startLatch.countDown();
    executor.shutdown();
    executor.awaitTermination(5, TimeUnit.SECONDS);

    var history = configRepository.findAllByMerchantIdOrderByEffectiveFromDescIdDesc(merchant.getId());
    assertThat(history).hasSize(2);
    assertThat(history.get(0).getEffectiveFrom()).isNotEqualTo(history.get(1).getEffectiveFrom());

    var effective = configRepository.findEffectiveConfig(merchant.getId(), history.get(0).getEffectiveFrom());
    assertThat(effective).isPresent();
  }
}
