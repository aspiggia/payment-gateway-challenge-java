package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@ControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ErrorResponse> handlePaymentNotFound(PaymentNotFoundException ex) {
    return paymentNotFound();
  }

  // A malformed id can't match any payment, so it is the same 404 (Spring's default would be 400).
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ErrorResponse> handleMalformedId(MethodArgumentTypeMismatchException ex) {
    return paymentNotFound();
  }

  @ExceptionHandler(InvalidPaymentRequestException.class)
  public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidPaymentRequestException ex) {
    return rejected("Invalid payment request", ex.getErrors());
  }

  // Not JSON, or a wrong-typed field. The message is fixed: Jackson's would echo the submitted value.
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {
    return rejected("Request body is not valid JSON or has a field of the wrong type", List.of());
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(BankUnavailableException ex) {
    LOG.warn("Bank unavailable: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
        .body(ErrorResponse.of("bank_unavailable", "The acquiring bank is unavailable; no payment was made"));
  }

  @ExceptionHandler(BankOutcomeUnknownException.class)
  public ResponseEntity<ErrorResponse> handleBankOutcomeUnknown(BankOutcomeUnknownException ex) {
    LOG.warn("Bank outcome unknown: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(ErrorResponse.of("bank_outcome_unknown",
        "The acquiring bank did not answer; the payment may or may not have been made"));
  }

  @ExceptionHandler(IdempotencyConflictException.class)
  public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.of("idempotency_conflict",
        "This Idempotency-Key was already used with a different request"));
  }

  @ExceptionHandler(IdempotencyRequestInProgressException.class)
  public ResponseEntity<ErrorResponse> handleIdempotencyInProgress(
      IdempotencyRequestInProgressException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.of(
        "idempotency_request_in_progress", "A request with this Idempotency-Key is still in progress"));
  }

  // Last resort. Framework exceptions (wrong method, unsupported media type) keep their own status.
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
    if (ex instanceof org.springframework.web.ErrorResponse frameworkError) {
      return ResponseEntity.status(frameworkError.getStatusCode())
          .body(ErrorResponse.of("request_error", "The request could not be processed"));
    }
    LOG.error("Unexpected error: {}", ex.getClass().getName());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ErrorResponse.of("internal_error", "Unexpected error; no payment details were exposed"));
  }

  private ResponseEntity<ErrorResponse> rejected(String message, List<ErrorResponse.FieldError> errors) {
    return ResponseEntity.badRequest().body(
        new ErrorResponse(PaymentStatus.REJECTED.getName(), "rejected", message, errors));
  }

  private ResponseEntity<ErrorResponse> paymentNotFound() {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ErrorResponse.of("payment_not_found", "Payment not found"));
  }
}
