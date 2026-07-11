package com.nazjara.cashbackrewards.cashbackconfig.exception;

/** Thrown when a cashback configuration operation references a merchant that does not exist. */
public class MerchantNotFoundException extends RuntimeException {

  public MerchantNotFoundException(Long merchantId) {
    super("Merchant not found: " + merchantId);
  }
}
