package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@ControllerAdvice
public class CommonExceptionHandler {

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

  private ResponseEntity<ErrorResponse> rejected(String message, List<ErrorResponse.FieldError> errors) {
    return ResponseEntity.badRequest().body(
        new ErrorResponse(PaymentStatus.REJECTED.getName(), "rejected", message, errors));
  }

  private ResponseEntity<ErrorResponse> paymentNotFound() {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ErrorResponse.of("payment_not_found", "Payment not found"));
  }
}
