package com.nazjara.cashbackrewards.earning.api;

import com.nazjara.cashbackrewards.earning.dto.EarnCashbackRequest;
import com.nazjara.cashbackrewards.earning.dto.EarnCashbackResponse;
import com.nazjara.cashbackrewards.earning.service.CashbackEarningService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cashback-entries")
@RequiredArgsConstructor
public class CashbackEarningController {

  private final CashbackEarningService service;

  /**
   * Records a completed purchase and earns cashback for it, subject to the merchant's effective
   * configuration and caps.
   *
   * @param request the purchase details to earn cashback for
   * @return the credited amount (possibly zero) and the resulting rewards balance
   */
  @PostMapping
  public EarnCashbackResponse earn(@Valid @RequestBody EarnCashbackRequest request) {
    return service.earn(request);
  }
}
