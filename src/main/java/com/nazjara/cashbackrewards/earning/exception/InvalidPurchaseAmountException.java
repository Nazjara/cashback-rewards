package com.nazjara.cashbackrewards.earning.exception;

/** Thrown when a purchase amount for earning is non-positive or exceeds the configured maximum. */
public class InvalidPurchaseAmountException extends RuntimeException {

  public InvalidPurchaseAmountException(String message) {
    super(message);
  }
}
