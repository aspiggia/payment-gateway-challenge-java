package com.checkout.payment.gateway.exception;

/** The Idempotency-Key was already used with a different request. */
public class IdempotencyConflictException extends RuntimeException {

  public IdempotencyConflictException() {
    super("Idempotency-Key already used with a different request");
  }
}
