package com.nazjara.cashbackrewards.refund.dao;

import com.nazjara.cashbackrewards.refund.model.RefundReversal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundReversalRepository extends JpaRepository<RefundReversal, Long> {

  Optional<RefundReversal> findByRefundEventId(String refundEventId);

  /**
   * Sums clawback amount across all reversals for a purchase.
   *
   * @param purchaseId the purchase to aggregate for
   * @return the summed clawback amount, or zero if no reversals exist
   */
  @Query("""
      SELECT COALESCE(SUM(r.clawbackAmount), 0) FROM RefundReversal r
      WHERE r.purchaseId = :purchaseId
      """)
  BigDecimal sumClawbackAmount(@Param("purchaseId") String purchaseId);

  /**
   * Sums refund amount for a purchase, excluding NO_EARNING reversals.
   *
   * @param purchaseId the purchase to aggregate for
   * @return the summed refund amount across all reversals except no-op (NO_EARNING) ones, or zero if none exist
   */
  @Query("""
      SELECT COALESCE(SUM(r.refundAmount), 0) FROM RefundReversal r
      WHERE r.purchaseId = :purchaseId AND r.status <> 'NO_EARNING'
      """)
  BigDecimal sumRefundAmount(@Param("purchaseId") String purchaseId);

  /**
   * Sums reversed (clawback) amount for a customer/merchant within a half-open UTC calendar-month window,
   * attributed to the earnings month of the related CashbackEntry.
   *
   * @param customerId the customer to aggregate for
   * @param merchantId the merchant to aggregate for
   * @param monthStart the inclusive start of the month window (for filtering by earned month)
   * @param monthEnd the exclusive end of the month window (for filtering by earned month)
   * @return the summed reversed amount, or zero if no entries fall in the window
   */
  @Query("""
      SELECT COALESCE(SUM(r.clawbackAmount), 0) FROM RefundReversal r
      JOIN CashbackEntry e ON r.purchaseId = e.purchaseId
      WHERE r.customerId = :customerId AND r.merchantId = :merchantId
      AND e.earnedAt >= :monthStart AND e.earnedAt < :monthEnd
      """)
  BigDecimal sumReversedAmountForMonth(@Param("customerId") Long customerId,
                                       @Param("merchantId") Long merchantId,
                                       @Param("monthStart") Instant monthStart,
                                       @Param("monthEnd") Instant monthEnd);
}
