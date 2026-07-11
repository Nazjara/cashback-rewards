package com.nazjara.cashbackrewards.cashbackconfig.api;

import com.nazjara.cashbackrewards.cashbackconfig.dto.DeactivateConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.exception.InvalidConfigChangeException;
import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigResponse;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.cashbackconfig.exception.MerchantNotFoundException;
import com.nazjara.cashbackrewards.cashbackconfig.exception.NoActiveConfigurationException;
import com.nazjara.cashbackrewards.cashbackconfig.exception.NoConfigurationFoundException;
import com.nazjara.cashbackrewards.cashbackconfig.dto.ReactivateConfigRequest;
import java.time.Clock;
import java.time.Instant;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/merchants/{merchantId}/cashback-config")
@RequiredArgsConstructor
public class MerchantCashbackConfigController {

  private final MerchantCashbackConfigService service;
  private final Clock clock;

  /**
   * Creates or updates the effective cashback configuration for a merchant.
   *
   * @param merchantId the merchant to configure
   * @param request the new rate/caps and acting admin
   * @return the newly effective configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   */
  @PutMapping
  public MerchantCashbackConfigResponse createOrUpdate(@PathVariable Long merchantId,
                                                        @Valid @RequestBody MerchantCashbackConfigRequest request) {
    return MerchantCashbackConfigResponse.from(service.createOrUpdateConfig(merchantId, request));
  }

  /**
   * Retrieves the cashback configuration effective for a merchant at a given instant, or now if omitted.
   *
   * @param merchantId the merchant to look up
   * @param asOf the instant to resolve the effective configuration at; defaults to now if omitted
   * @return the effective configuration
   * @throws NoConfigurationFoundException if the merchant has never had a configuration
   */
  @GetMapping
  public MerchantCashbackConfigResponse getConfig(@PathVariable Long merchantId,
                                                   @RequestParam(required = false) Instant asOf) {
    var pointInTime = asOf != null ? asOf : clock.instant();
    return service.getConfig(merchantId, pointInTime)
        .map(MerchantCashbackConfigResponse::from)
        .orElseThrow(() -> new NoConfigurationFoundException(merchantId));
  }

  /**
   * Deactivates a merchant's currently effective cashback configuration.
   *
   * @param merchantId the merchant whose configuration is deactivated
   * @param request the acting admin
   * @return the newly persisted, deactivated configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   * @throws NoActiveConfigurationException if the merchant has no configuration to deactivate
   */
  @PostMapping("/deactivate")
  public MerchantCashbackConfigResponse deactivate(@PathVariable Long merchantId,
                                                    @Valid @RequestBody DeactivateConfigRequest request) {
    return MerchantCashbackConfigResponse.from(service.deactivateConfig(merchantId, request));
  }

  /**
   * Reactivates a merchant's cashback configuration, optionally overriding rate/caps.
   *
   * @param merchantId the merchant whose configuration is reactivated
   * @param request the optional rate/caps override (all three or none) and acting admin
   * @return the newly persisted, active configuration
   * @throws MerchantNotFoundException if no merchant exists with the given id
   * @throws NoActiveConfigurationException if the merchant has no configuration to reactivate
   * @throws InvalidConfigChangeException if the override is partial or out of range
   */
  @PostMapping("/reactivate")
  public MerchantCashbackConfigResponse reactivate(@PathVariable Long merchantId,
                                                    @Valid @RequestBody ReactivateConfigRequest request) {
    return MerchantCashbackConfigResponse.from(service.reactivateConfig(merchantId, request));
  }
}
