package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.model.ErrorResponse.FieldError;
import java.util.List;

public class InvalidPaymentRequestException extends RuntimeException {

  private final List<FieldError> errors;

  public InvalidPaymentRequestException(List<FieldError> errors) {
    super("Invalid payment request: " + errors.size() + " field(s)");
    this.errors = errors;
  }

  public List<FieldError> getErrors() {
    return errors;
  }
}
