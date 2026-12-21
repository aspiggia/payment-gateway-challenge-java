package com.checkout.payment.gateway.exception;

/** A request with the same Idempotency-Key is still being processed. */
public class IdempotencyRequestInProgressException extends RuntimeException {

  public IdempotencyRequestInProgressException() {
    super("A request with this Idempotency-Key is still in progress");
  }
}
