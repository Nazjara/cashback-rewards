package com.nazjara.cashbackrewards.refund.dto;

import com.nazjara.cashbackrewards.refund.RefundReversalStatus;

import java.math.BigDecimal;

public record RefundResult(
    String refundEventId,
    BigDecimal clawbackAmount,
    BigDecimal balance,
    RefundReversalStatus status) {
}
