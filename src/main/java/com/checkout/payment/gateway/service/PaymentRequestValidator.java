package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.model.ErrorResponse.FieldError;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Plain validation rules from the brief. Messages name the field and the rule, never the value. */
public class PaymentRequestValidator {

  private static final Set<String> CURRENCIES = Set.of("GBP", "EUR", "USD");

  private final Clock clock;

  public PaymentRequestValidator(Clock clock) {
    this.clock = clock;
  }

  public List<FieldError> validate(PostPaymentRequest request) {
    List<FieldError> errors = new ArrayList<>();
    checkCardNumber(request.cardNumber(), errors);
    checkExpiryMonth(request.expiryMonth(), errors);
    checkExpiryYear(request.expiryYear(), errors);
    checkNotExpired(request.expiryMonth(), request.expiryYear(), errors);
    checkCurrency(request.currency(), errors);
    checkAmount(request.amount(), errors);
    checkCvv(request.cvv(), errors);
    return errors;
  }

  /** The header is optional; when present it must be non-blank and at most 255 characters. */
  public List<FieldError> validateIdempotencyKey(String key) {
    if (key == null) {
      return List.of();
    }
    if (key.isBlank()) {
      return List.of(new FieldError("Idempotency-Key", "must not be blank"));
    }
    if (key.length() > 255) {
      return List.of(new FieldError("Idempotency-Key", "must be at most 255 characters"));
    }
    return List.of();
  }

  private void checkCardNumber(String cardNumber, List<FieldError> errors) {
    if (cardNumber == null) {
      errors.add(new FieldError("card_number", "is required"));
    } else if (!isDigitsOfLength(cardNumber, 14, 19)) {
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
    } else if (!isDigitsOfLength(cvv, 3, 4)) {
      errors.add(new FieldError("cvv", "must be 3 to 4 digits"));
    }
  }

  private boolean isDigitsOfLength(String value, int min, int max) {
    if (value.length() < min || value.length() > max) {
      return false;
    }
    for (int i = 0; i < value.length(); i++) {
      if (value.charAt(i) < '0' || value.charAt(i) > '9') {
        return false;
      }
    }
    return true;
  }
}
