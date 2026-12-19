package com.checkout.payment.gateway.exception;

/** The bank certainly did not process the payment (bad response, or the request was never sent). */
public class BankUnavailableException extends RuntimeException {

  public BankUnavailableException(String message) {
    super(message);
  }

  public BankUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
