package com.nazjara.cashbackrewards.cashbackconfig.model;

import com.nazjara.cashbackrewards.cashbackconfig.ConfigStatus;
import com.nazjara.cashbackrewards.merchant.model.Merchant;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "merchant_cashback_config")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MerchantCashbackConfig {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "merchant_id", nullable = false)
  private Merchant merchant;

  @Column(name = "rate", nullable = false, precision = 5, scale = 4)
  private BigDecimal rate;

  @Column(name = "per_transaction_cap", nullable = false, precision = 19, scale = 2)
  private BigDecimal perTransactionCap;

  @Column(name = "monthly_cap", nullable = false, precision = 19, scale = 2)
  private BigDecimal monthlyCap;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private ConfigStatus status;

  @Column(name = "effective_from", nullable = false)
  private Instant effectiveFrom;

  @Column(name = "created_by", nullable = false, length = 100)
  private String createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;
}
