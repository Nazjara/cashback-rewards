package com.nazjara.cashbackrewards.cashbackconfig.dao;

import com.nazjara.cashbackrewards.cashbackconfig.model.MerchantCashbackConfig;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantCashbackConfigRepository extends JpaRepository<MerchantCashbackConfig, Long> {

  Optional<MerchantCashbackConfig> findFirstByMerchantIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
      Long merchantId, Instant asOf);

  default Optional<MerchantCashbackConfig> findEffectiveConfig(Long merchantId, Instant asOf) {
    return findFirstByMerchantIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(merchantId, asOf);
  }

  List<MerchantCashbackConfig> findAllByMerchantIdOrderByEffectiveFromDescIdDesc(Long merchantId);
}
