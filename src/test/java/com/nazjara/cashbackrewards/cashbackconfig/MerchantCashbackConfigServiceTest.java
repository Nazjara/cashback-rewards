package com.nazjara.cashbackrewards.cashbackconfig;

import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.exception.MerchantNotFoundException;
import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.merchant.model.Merchant;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MerchantCashbackConfigServiceTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-07-08T00:00:00Z");

  @Mock
  private MerchantRepository merchantRepository;

  @Mock
  private MerchantCashbackConfigRepository configRepository;

  private MerchantCashbackConfigService service;

  @BeforeEach
  void setUp() {
    var clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    service = new MerchantCashbackConfigService(merchantRepository, configRepository, clock);
  }

  @Test
  void createOrUpdateConfigPersistsFractionRateAndScaledCaps() {
    var merchant = Merchant.builder().id(1L).name("Acme Retail").build();
    var request = new MerchantCashbackConfigRequest(new BigDecimal("2.5"), new BigDecimal("5"), new BigDecimal("50"), "admin");
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.save(any(MerchantCashbackConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

    var saved = service.createOrUpdateConfig(1L, request);

    assertThat(saved.getRate()).isEqualByComparingTo("0.0250");
    assertThat(saved.getPerTransactionCap()).isEqualByComparingTo("5.00");
    assertThat(saved.getMonthlyCap()).isEqualByComparingTo("50.00");
    assertThat(saved.getStatus()).isEqualTo(ConfigStatus.ACTIVE);
    assertThat(saved.getEffectiveFrom()).isEqualTo(FIXED_NOW);
    assertThat(saved.getCreatedBy()).isEqualTo("admin");
  }

  @Test
  void createOrUpdateConfigRejectsUnknownMerchant() {
    var request = new MerchantCashbackConfigRequest(new BigDecimal("2.5"), new BigDecimal("5"), new BigDecimal("50"), "admin");
    when(merchantRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.createOrUpdateConfig(99L, request))
        .isInstanceOf(MerchantNotFoundException.class);
  }

  @Test
  void getConfigReturnsEmptyWhenNoEffectiveConfigExists() {
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.empty());

    var result = service.getConfig(1L, FIXED_NOW);

    assertThat(result).isEmpty();
  }
}
