package com.nazjara.cashbackrewards.earning.dao;

import com.nazjara.cashbackrewards.earning.model.RewardsBalance;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RewardsBalanceRepository extends JpaRepository<RewardsBalance, Long> {

  Optional<RewardsBalance> findByCustomerIdAndMerchantId(Long customerId, Long merchantId);

  /**
   * Finds and locks a customer's rewards balance for a merchant, serializing concurrent earn/reversal
   * operations for that pair so the monthly cap can never be exceeded under concurrent access.
   *
   * @param customerId the customer whose balance to lock
   * @param merchantId the merchant whose balance to lock
   * @return the locked balance row, or empty if this customer/merchant pair has no balance yet
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT b FROM RewardsBalance b WHERE b.customerId = :customerId AND b.merchantId = :merchantId")
  Optional<RewardsBalance> findByCustomerIdAndMerchantIdForUpdate(@Param("customerId") Long customerId,
                                                                   @Param("merchantId") Long merchantId);
}
