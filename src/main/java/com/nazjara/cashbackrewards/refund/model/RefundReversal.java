package com.nazjara.cashbackrewards.refund.model;

import com.nazjara.cashbackrewards.refund.RefundReversalStatus;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "refund_reversal", uniqueConstraints = @UniqueConstraint(columnNames = "refund_event_id"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundReversal {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "refund_event_id", nullable = false, length = 100)
  private String refundEventId;

  @Column(name = "purchase_id", nullable = false, length = 100)
  private String purchaseId;

  @Column(name = "customer_id", nullable = false)
  private Long customerId;

  @Column(name = "merchant_id", nullable = false)
  private Long merchantId;

  @Column(name = "refund_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal refundAmount;

  @Column(name = "clawback_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal clawbackAmount;

  @Column(name = "status", nullable = false)
  @Enumerated(EnumType.STRING)
  private RefundReversalStatus status;

  @Column(name = "reversed_at", nullable = false)
  private Instant reversedAt;
}
