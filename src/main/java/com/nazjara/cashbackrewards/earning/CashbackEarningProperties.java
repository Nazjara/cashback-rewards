package com.nazjara.cashbackrewards.earning;

import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "cashback.earning")
@Getter
@Setter
public class CashbackEarningProperties {

  private BigDecimal maxPurchaseAmount = new BigDecimal("1000000.00");
}
