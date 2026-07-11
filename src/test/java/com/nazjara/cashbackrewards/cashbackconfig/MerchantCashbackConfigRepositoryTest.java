package com.nazjara.cashbackrewards.cashbackconfig;

import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MerchantCashbackConfigRepositoryTest {

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigRepository configRepository;

  @Test
  void findEffectiveConfigReturnsMostRecentRowNotAfterGivenInstant() {
    var merchant = merchantRepository.findAll().getFirst();
    var now = Instant.now();

    var older = configRepository.save(MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0100"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now.minus(2, ChronoUnit.DAYS))
        .createdBy("admin")
        .createdAt(now.minus(2, ChronoUnit.DAYS))
        .build());

    var newer = configRepository.save(MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("10.00"))
        .monthlyCap(new BigDecimal("100.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now.minus(1, ChronoUnit.DAYS))
        .createdBy("admin")
        .createdAt(now.minus(1, ChronoUnit.DAYS))
        .build());

    var beforeChange = configRepository.findEffectiveConfig(merchant.getId(), now.minus(36, ChronoUnit.HOURS));
    var afterChange = configRepository.findEffectiveConfig(merchant.getId(), now);

    assertThat(beforeChange).contains(older);
    assertThat(afterChange).contains(newer);
  }

  @Test
  void findEffectiveConfigReturnsEmptyWhenMerchantHasNoConfig() {
    var merchant = merchantRepository.findAll().getFirst();

    var effective = configRepository.findEffectiveConfig(merchant.getId(), Instant.now());

    assertThat(effective).isEmpty();
  }

  @Test
  void findAllByMerchantOrderedReturnsFullHistoryNewestFirst() {
    var merchant = merchantRepository.findAll().getFirst();
    var now = Instant.now();

    var first = configRepository.save(MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0100"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now.minus(2, ChronoUnit.DAYS))
        .createdBy("admin")
        .createdAt(now.minus(2, ChronoUnit.DAYS))
        .build());

    var second = configRepository.save(MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("10.00"))
        .monthlyCap(new BigDecimal("100.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now.minus(1, ChronoUnit.DAYS))
        .createdBy("admin")
        .createdAt(now.minus(1, ChronoUnit.DAYS))
        .build());

    var history = configRepository.findAllByMerchantIdOrderByEffectiveFromDescIdDesc(merchant.getId());

    assertThat(history).containsExactly(second, first);
  }
}
