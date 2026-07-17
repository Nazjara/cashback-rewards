package com.nazjara.cashbackrewards.refund.api;

import com.nazjara.cashbackrewards.refund.dto.RefundRequest;
import com.nazjara.cashbackrewards.refund.dto.RefundResult;
import com.nazjara.cashbackrewards.refund.service.CashbackReversalService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/refunds")
@RequiredArgsConstructor
public class RefundController {

  private final CashbackReversalService service;

  /**
   * Reverses (claws back) cashback for a purchase refund, fully or partially, against the
   * merchant's original earning. Idempotent per {@code refundEventId}.
   *
   * @param request the refund details to reverse cashback for
   * @return the clawed-back amount (possibly zero), the resulting rewards balance, and the outcome status
   */
  @PostMapping
  public RefundResult refund(@Valid @RequestBody RefundRequest request) {
    return service.reverse(request);
  }
}
