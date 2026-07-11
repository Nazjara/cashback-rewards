package com.nazjara.cashbackrewards.cashbackconfig.exception;

/** Thrown when a merchant has never had a cashback configuration created. */
public class NoConfigurationFoundException extends RuntimeException {

  public NoConfigurationFoundException(Long merchantId) {
    super("No cashback configuration found for merchant: " + merchantId);
  }
}
