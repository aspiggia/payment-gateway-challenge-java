package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@ControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  private static final int TOP_FRAMES = 5;

  private final MeterRegistry meterRegistry;

  public CommonExceptionHandler(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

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
    meterRegistry.counter("payments", "outcome", "rejected").increment();
    LOG.info("Payment outcome=Rejected errors=[body]");
    return rejected("Request body is not valid JSON or has a field of the wrong type", List.of());
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(BankUnavailableException ex) {
    Integer bankStatus = ex.getBankStatus();
    String cause = causeClass(ex);
    // A bank 4xx means the gateway sent a bad request, which is a gateway bug, not a bank outage.
    if (bankStatus != null && bankStatus >= 400 && bankStatus < 500) {
      LOG.error("Bank rejected the gateway request: {} (cause={}, bank_status={})",
          ex.getMessage(), cause, bankStatus);
    } else {
      LOG.warn("Bank unavailable: {} (cause={}, bank_status={})", ex.getMessage(), cause,
          bankStatus == null ? "none" : bankStatus);
    }
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
        .body(ErrorResponse.of("bank_unavailable", "The acquiring bank is unavailable; no payment was made"));
  }

  @ExceptionHandler(BankOutcomeUnknownException.class)
  public ResponseEntity<ErrorResponse> handleBankOutcomeUnknown(BankOutcomeUnknownException ex) {
    // ERROR: money may have moved without the gateway knowing.
    LOG.error("Bank outcome unknown: {} (cause={})", ex.getMessage(),
        causeClass(ex));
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
    // Never getMessage() or the exception itself: messages can contain submitted values.
    LOG.error("Unexpected error: {} at {}", ex.getClass().getName(), topFrames(ex));
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ErrorResponse.of("internal_error", "Unexpected error; no payment details were exposed"));
  }

  // Class only, never the message: it can carry the bank URL or body.
  private static String causeClass(Exception ex) {
    return ex.getCause() == null ? "none" : NestedExceptionUtils.getMostSpecificCause(ex).getClass().getName();
  }

  private static String topFrames(Exception ex) {
    StackTraceElement[] frames = ex.getStackTrace();
    StringBuilder where = new StringBuilder();
    for (int i = 0; i < Math.min(frames.length, TOP_FRAMES); i++) {
      where.append(i == 0 ? "" : " <- ").append(frames[i]);
    }
    return where.toString();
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
