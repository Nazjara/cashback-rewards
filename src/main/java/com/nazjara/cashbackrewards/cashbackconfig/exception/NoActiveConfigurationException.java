package com.nazjara.cashbackrewards.cashbackconfig.exception;

/** Thrown when deactivating or reactivating a merchant that has no existing cashback configuration. */
public class NoActiveConfigurationException extends RuntimeException {

  public NoActiveConfigurationException(Long merchantId) {
    super("No cashback configuration exists to change for merchant: " + merchantId);
  }
}
