package com.nazjara.cashbackrewards.cashbackconfig;

import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.dto.DeactivateConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.dto.ReactivateConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.exception.InvalidConfigChangeException;
import com.nazjara.cashbackrewards.cashbackconfig.exception.NoActiveConfigurationException;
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
class MerchantCashbackConfigServiceLifecycleTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-07-08T00:00:00Z");

  @Mock
  private MerchantRepository merchantRepository;

  @Mock
  private MerchantCashbackConfigRepository configRepository;

  private MerchantCashbackConfigService service;
  private Merchant merchant;

  @BeforeEach
  void setUp() {
    var clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    service = new MerchantCashbackConfigService(merchantRepository, configRepository, clock);
    merchant = Merchant.builder().id(1L).name("Acme Retail").build();
  }

  @Test
  void deactivateConfigPreservesLastValuesAndFlipsStatus() {
    var active = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(active));
    when(configRepository.save(any(MerchantCashbackConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

    var deactivated = service.deactivateConfig(1L, new DeactivateConfigRequest("admin"));

    assertThat(deactivated.getStatus()).isEqualTo(ConfigStatus.DEACTIVATED);
    assertThat(deactivated.getRate()).isEqualByComparingTo("0.0250");
    assertThat(deactivated.getPerTransactionCap()).isEqualByComparingTo("5.00");
    assertThat(deactivated.getMonthlyCap()).isEqualByComparingTo("50.00");
  }

  @Test
  void deactivateConfigRejectsMerchantWithNoConfig() {
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.deactivateConfig(1L, new DeactivateConfigRequest("admin")))
        .isInstanceOf(NoActiveConfigurationException.class);
  }

  @Test
  void deactivateConfigRejectsAlreadyDeactivatedConfig() {
    var deactivated = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.DEACTIVATED)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(deactivated));

    assertThatThrownBy(() -> service.deactivateConfig(1L, new DeactivateConfigRequest("admin")))
        .isInstanceOf(InvalidConfigChangeException.class);
  }

  @Test
  void reactivateConfigResumesLastValuesWhenNoOverrideSupplied() {
    var deactivated = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.DEACTIVATED)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(deactivated));
    when(configRepository.save(any(MerchantCashbackConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

    var reactivated = service.reactivateConfig(1L, new ReactivateConfigRequest(null, null, null, "admin"));

    assertThat(reactivated.getStatus()).isEqualTo(ConfigStatus.ACTIVE);
    assertThat(reactivated.getRate()).isEqualByComparingTo("0.0250");
    assertThat(reactivated.getPerTransactionCap()).isEqualByComparingTo("5.00");
  }

  @Test
  void reactivateConfigUsesSuppliedOverrideValues() {
    var deactivated = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.DEACTIVATED)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(deactivated));
    when(configRepository.save(any(MerchantCashbackConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

    var reactivated = service.reactivateConfig(1L,
        new ReactivateConfigRequest(new BigDecimal("5.00"), new BigDecimal("10.00"), new BigDecimal("100.00"), "admin"));

    assertThat(reactivated.getRate()).isEqualByComparingTo("0.0500");
    assertThat(reactivated.getPerTransactionCap()).isEqualByComparingTo("10.00");
    assertThat(reactivated.getMonthlyCap()).isEqualByComparingTo("100.00");
  }

  @Test
  void reactivateConfigRejectsPartialOverride() {
    var deactivated = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.DEACTIVATED)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(deactivated));

    assertThatThrownBy(() -> service.reactivateConfig(1L,
        new ReactivateConfigRequest(new BigDecimal("5.00"), null, null, "admin")))
        .isInstanceOf(InvalidConfigChangeException.class);
  }

  @Test
  void reactivateConfigRejectsAlreadyActiveConfig() {
    var active = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(new BigDecimal("0.0250"))
        .perTransactionCap(new BigDecimal("5.00"))
        .monthlyCap(new BigDecimal("50.00"))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(FIXED_NOW.minusSeconds(3600))
        .createdBy("admin")
        .createdAt(FIXED_NOW.minusSeconds(3600))
        .build();
    when(merchantRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(merchant));
    when(configRepository.findEffectiveConfig(1L, FIXED_NOW)).thenReturn(Optional.of(active));

    assertThatThrownBy(() -> service.reactivateConfig(1L, new ReactivateConfigRequest(null, null, null, "admin")))
        .isInstanceOf(InvalidConfigChangeException.class);
  }
}
