package com.nazjara.cashbackrewards.earning.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "cashback_entry", uniqueConstraints = @UniqueConstraint(columnNames = "purchase_id"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashbackEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "purchase_id", nullable = false, length = 100)
  private String purchaseId;

  @Column(name = "customer_id", nullable = false)
  private Long customerId;

  @Column(name = "merchant_id", nullable = false)
  private Long merchantId;

  @Column(name = "purchase_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal purchaseAmount;

  @Column(name = "amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Column(name = "earned_at", nullable = false)
  private Instant earnedAt;
}
