package com.nazjara.cashbackrewards.refund.calculator;

import com.nazjara.cashbackrewards.refund.RefundReversalStatus;

import java.math.BigDecimal;

public record ClawbackResult(BigDecimal clawbackAmount, RefundReversalStatus status) {
}
