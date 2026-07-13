package com.nazjara.cashbackrewards.earning.dao;

import com.nazjara.cashbackrewards.earning.model.CashbackEntry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CashbackEntryRepository extends JpaRepository<CashbackEntry, Long> {

  Optional<CashbackEntry> findByPurchaseId(String purchaseId);

  /**
   * Sums credited cashback for a customer/merchant within a half-open UTC calendar-month window.
   *
   * @param customerId the customer to aggregate for
   * @param merchantId the merchant to aggregate for
   * @param monthStart the inclusive start of the month window
   * @param monthEnd the exclusive end of the month window
   * @return the summed credited amount, or zero if no entries fall in the window
   */
  @Query("""
      SELECT COALESCE(SUM(e.amount), 0) FROM CashbackEntry e
      WHERE e.customerId = :customerId AND e.merchantId = :merchantId
      AND e.earnedAt >= :monthStart AND e.earnedAt < :monthEnd
      """)
  BigDecimal sumCreditedAmount(@Param("customerId") Long customerId,
                               @Param("merchantId") Long merchantId,
                               @Param("monthStart") Instant monthStart,
                               @Param("monthEnd") Instant monthEnd);
}
