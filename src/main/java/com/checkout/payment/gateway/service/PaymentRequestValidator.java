package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.controller.PaymentGatewayController;
import com.checkout.payment.gateway.model.ErrorResponse.FieldError;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Plain validation rules from the brief. Messages name the field and the rule, never the value. */
public class PaymentRequestValidator {

  private static final Set<String> CURRENCIES = Set.of("GBP", "EUR", "USD");

  private static final Pattern CARD_NUMBER = Pattern.compile("[0-9]{14,19}");
  private static final Pattern CVV = Pattern.compile("[0-9]{3,4}");

  private final Clock clock;

  public PaymentRequestValidator(Clock clock) {
    this.clock = clock;
  }

  /** Body and Idempotency-Key header together, so every failing field is reported at once. */
  public List<FieldError> validate(PostPaymentRequest request, String idempotencyKey) {
    List<FieldError> errors = new ArrayList<>();
    checkCardNumber(request.cardNumber(), errors);
    checkExpiryMonth(request.expiryMonth(), errors);
    checkExpiryYear(request.expiryYear(), errors);
    checkNotExpired(request.expiryMonth(), request.expiryYear(), errors);
    checkCurrency(request.currency(), errors);
    checkAmount(request.amount(), errors);
    checkCvv(request.cvv(), errors);
    checkIdempotencyKey(idempotencyKey, errors);
    return errors;
  }

  /** The header is optional; when present it must be non-blank and at most 255 characters. */
  private void checkIdempotencyKey(String key, List<FieldError> errors) {
    String header = PaymentGatewayController.IDEMPOTENCY_KEY_HEADER;
    if (key == null) {
      return;
    }
    if (key.isBlank()) {
      errors.add(new FieldError(header, "must not be blank"));
    } else if (key.length() > 255) {
      errors.add(new FieldError(header, "must be at most 255 characters"));
    }
  }

  private void checkCardNumber(String cardNumber, List<FieldError> errors) {
    if (cardNumber == null) {
      errors.add(new FieldError("card_number", "is required"));
    } else if (!CARD_NUMBER.matcher(cardNumber).matches()) {
      errors.add(new FieldError("card_number", "must be 14 to 19 digits"));
    }
  }

  private void checkExpiryMonth(Integer month, List<FieldError> errors) {
    if (month == null) {
      errors.add(new FieldError("expiry_month", "is required"));
    } else if (month < 1 || month > 12) {
      errors.add(new FieldError("expiry_month", "must be between 1 and 12"));
    }
  }

  private void checkExpiryYear(Integer year, List<FieldError> errors) {
    if (year == null) {
      errors.add(new FieldError("expiry_year", "is required"));
    }
  }

  // A card is valid until the end of its expiry month.
  private void checkNotExpired(Integer month, Integer year, List<FieldError> errors) {
    if (month == null || year == null || month < 1 || month > 12) {
      return;
    }
    if (YearMonth.of(year, month).isBefore(YearMonth.now(clock))) {
      errors.add(new FieldError("expiry_date", "must not be in the past"));
    }
  }

  private void checkCurrency(String currency, List<FieldError> errors) {
    if (currency == null) {
      errors.add(new FieldError("currency", "is required"));
    } else if (!CURRENCIES.contains(currency)) {
      errors.add(new FieldError("currency", "must be one of GBP, EUR, USD"));
    }
  }

  private void checkAmount(Integer amount, List<FieldError> errors) {
    if (amount == null) {
      errors.add(new FieldError("amount", "is required"));
    } else if (amount < 1) {
      errors.add(new FieldError("amount", "must be at least 1"));
    }
  }

  private void checkCvv(String cvv, List<FieldError> errors) {
    if (cvv == null) {
      errors.add(new FieldError("cvv", "is required"));
    } else if (!CVV.matcher(cvv).matches()) {
      errors.add(new FieldError("cvv", "must be 3 to 4 digits"));
    }
  }
}
