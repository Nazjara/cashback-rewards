package com.nazjara.cashbackrewards.cashbackconfig.service;

import com.nazjara.cashbackrewards.cashbackconfig.ConfigStatus;
import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import com.nazjara.cashbackrewards.cashbackconfig.dao.MerchantCashbackConfigRepository;
import com.nazjara.cashbackrewards.cashbackconfig.dto.DeactivateConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.dto.ReactivateConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.exception.InvalidConfigChangeException;
import com.nazjara.cashbackrewards.cashbackconfig.exception.MerchantNotFoundException;
import com.nazjara.cashbackrewards.cashbackconfig.exception.NoActiveConfigurationException;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class MerchantCashbackConfigService {

  private static final int RATE_SCALE = 4;
  private static final int MONEY_SCALE = 2;
  private static final BigDecimal PERCENT_DIVISOR = BigDecimal.valueOf(100);

  private final MerchantRepository merchantRepository;
  private final MerchantCashbackConfigRepository configRepository;
  private final Clock clock;

  /**
   * Creates a new effective cashback configuration row for a merchant, appending to its audit history.
   *
   * @param merchantId the merchant to configure
   * @param request the new rate/caps and acting admin
   * @return the newly persisted, now-effective configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   */
  @Transactional
  public MerchantCashbackConfig createOrUpdateConfig(Long merchantId, MerchantCashbackConfigRequest request) {
    var merchant = merchantRepository.findByIdForUpdate(merchantId)
        .orElseThrow(() -> new MerchantNotFoundException(merchantId));

    var now = clock.instant();
    var config = MerchantCashbackConfig.builder()
        .merchant(merchant)
        .rate(toFraction(request.ratePercent()))
        .perTransactionCap(request.perTransactionCap().setScale(MONEY_SCALE, RoundingMode.HALF_UP))
        .monthlyCap(request.monthlyCap().setScale(MONEY_SCALE, RoundingMode.HALF_UP))
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now)
        .createdBy(request.actor())
        .createdAt(now)
        .build();

    var saved = configRepository.save(config);
    log.info("Merchant {} cashback config saved by {}: rate={}, perTransactionCap={}, monthlyCap={}",
        merchantId, request.actor(), saved.getRate(), saved.getPerTransactionCap(), saved.getMonthlyCap());
    return saved;
  }

  /**
   * Resolves the cashback configuration in force for a merchant at a given instant.
   *
   * @param merchantId the merchant to look up
   * @param asOf the instant to resolve the effective configuration at
   * @return the effective configuration, or empty if the merchant has never had one
   */
  @Transactional(readOnly = true)
  public Optional<MerchantCashbackConfig> getConfig(Long merchantId, Instant asOf) {
    return configRepository.findEffectiveConfig(merchantId, asOf);
  }

  /**
   * Deactivates a merchant's currently effective cashback configuration, preserving its rate and caps.
   *
   * @param merchantId the merchant whose configuration is deactivated
   * @param request the acting admin
   * @return the newly persisted, deactivated configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   * @throws NoActiveConfigurationException if the merchant has no configuration to deactivate
   */
  @Transactional
  public MerchantCashbackConfig deactivateConfig(Long merchantId, DeactivateConfigRequest request) {
    merchantRepository.findByIdForUpdate(merchantId)
        .orElseThrow(() -> new MerchantNotFoundException(merchantId));

    var now = clock.instant();
    var current = configRepository.findEffectiveConfig(merchantId, now)
        .orElseThrow(() -> new NoActiveConfigurationException(merchantId));

    if (current.getStatus() == ConfigStatus.DEACTIVATED) {
      throw new InvalidConfigChangeException("Cashback configuration is already deactivated for merchant: " + merchantId);
    }

    var deactivated = MerchantCashbackConfig.builder()
        .merchant(current.getMerchant())
        .rate(current.getRate())
        .perTransactionCap(current.getPerTransactionCap())
        .monthlyCap(current.getMonthlyCap())
        .status(ConfigStatus.DEACTIVATED)
        .effectiveFrom(now)
        .createdBy(request.actor())
        .createdAt(now)
        .build();

    var saved = configRepository.save(deactivated);
    log.info("Merchant {} cashback program deactivated by {}", merchantId, request.actor());
    return saved;
  }

  /**
   * Reactivates a merchant's cashback configuration, either resuming its last rate/caps or applying a
   * full rate + per-transaction cap + monthly cap override supplied together.
   *
   * @param merchantId the merchant whose configuration is reactivated
   * @param request the optional rate/caps override (all three or none) and acting admin
   * @return the newly persisted, active configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   * @throws NoActiveConfigurationException if the merchant has no configuration to reactivate
   * @throws InvalidConfigChangeException if the override is partial or out of range
   */
  @Transactional
  public MerchantCashbackConfig reactivateConfig(Long merchantId, ReactivateConfigRequest request) {
    merchantRepository.findByIdForUpdate(merchantId)
        .orElseThrow(() -> new MerchantNotFoundException(merchantId));

    var now = clock.instant();
    var current = configRepository.findEffectiveConfig(merchantId, now)
        .orElseThrow(() -> new NoActiveConfigurationException(merchantId));

    if (current.getStatus() == ConfigStatus.ACTIVE) {
      throw new InvalidConfigChangeException("Cashback configuration is already active for merchant: " + merchantId);
    }

    var overrideCount = Stream.of(request.ratePercent(), request.perTransactionCap(), request.monthlyCap())
        .filter(Objects::nonNull)
        .count();
    if (overrideCount != 0 && overrideCount != 3) {
      throw new InvalidConfigChangeException(
          "Reactivation requires either all of ratePercent/perTransactionCap/monthlyCap or none of them");
    }

    var useOverride = overrideCount == 3;
    var rate = useOverride ? toFraction(validatedRatePercent(request.ratePercent())) : current.getRate();
    var perTransactionCap = useOverride
        ? validatedCap(request.perTransactionCap()).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
        : current.getPerTransactionCap();
    var monthlyCap = useOverride
        ? validatedCap(request.monthlyCap()).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
        : current.getMonthlyCap();

    var reactivated = MerchantCashbackConfig.builder()
        .merchant(current.getMerchant())
        .rate(rate)
        .perTransactionCap(perTransactionCap)
        .monthlyCap(monthlyCap)
        .status(ConfigStatus.ACTIVE)
        .effectiveFrom(now)
        .createdBy(request.actor())
        .createdAt(now)
        .build();

    var saved = configRepository.save(reactivated);
    log.info("Merchant {} cashback program reactivated by {}", merchantId, request.actor());
    return saved;
  }

  private BigDecimal validatedRatePercent(BigDecimal ratePercent) {
    if (ratePercent.compareTo(BigDecimal.ZERO) < 0 || ratePercent.compareTo(PERCENT_DIVISOR) > 0) {
      throw new InvalidConfigChangeException("Rate must be between 0 and 100 percent");
    }
    return ratePercent;
  }

  private BigDecimal validatedCap(BigDecimal cap) {
    if (cap.compareTo(BigDecimal.ZERO) < 0) {
      throw new InvalidConfigChangeException("Caps must not be negative");
    }
    return cap;
  }

  private BigDecimal toFraction(BigDecimal ratePercent) {
    return ratePercent.divide(PERCENT_DIVISOR, RATE_SCALE, RoundingMode.HALF_UP);
  }
}
