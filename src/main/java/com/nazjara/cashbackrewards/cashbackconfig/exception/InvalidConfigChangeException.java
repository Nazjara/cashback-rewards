package com.nazjara.cashbackrewards.cashbackconfig.exception;

/** Thrown when a reactivation request supplies an invalid or partial override of rate/caps. */
public class InvalidConfigChangeException extends RuntimeException {

  public InvalidConfigChangeException(String message) {
    super(message);
  }
}
