package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** The single error body for every failure. {@code status} is only set for Rejected requests. */
public record ErrorResponse(
    @JsonInclude(JsonInclude.Include.NON_NULL) String status,
    String code,
    String message,
    List<FieldError> errors) {

  public record FieldError(String field, String message) {
  }

  public static ErrorResponse of(String code, String message) {
    return new ErrorResponse(null, code, message, List.of());
  }
}
