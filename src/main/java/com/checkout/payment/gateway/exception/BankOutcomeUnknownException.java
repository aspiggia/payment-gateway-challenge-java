package com.checkout.payment.gateway.exception;

/** The request may have reached the bank, so the card may have been charged. */
public class BankOutcomeUnknownException extends RuntimeException {

  public BankOutcomeUnknownException(String message) {
    super(message);
  }

  public BankOutcomeUnknownException(String message, Throwable cause) {
    super(message, cause);
  }
}
