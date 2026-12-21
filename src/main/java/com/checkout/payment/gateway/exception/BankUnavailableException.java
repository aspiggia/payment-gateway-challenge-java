package com.checkout.payment.gateway.exception;

/** The bank certainly did not process the payment (bad response, or the request was never sent). */
public class BankUnavailableException extends RuntimeException {

  private final Integer bankStatus;

  public BankUnavailableException(String message) {
    super(message);
    this.bankStatus = null;
  }

  public BankUnavailableException(String message, Throwable cause) {
    this(message, cause, null);
  }

  public BankUnavailableException(String message, Throwable cause, Integer bankStatus) {
    super(message, cause);
    this.bankStatus = bankStatus;
  }

  /** The bank's HTTP status, or null when the bank gave no HTTP answer. */
  public Integer getBankStatus() {
    return bankStatus;
  }
}
