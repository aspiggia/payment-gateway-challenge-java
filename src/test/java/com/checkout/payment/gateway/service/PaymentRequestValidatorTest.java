package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.model.ErrorResponse.FieldError;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaymentRequestValidatorTest {

  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2030-06-15T10:00:00Z"), ZoneOffset.UTC);

  private final PaymentRequestValidator validator = new PaymentRequestValidator(FIXED_CLOCK);

  private List<FieldError> validate(PostPaymentRequest request) {
    return validator.validate(request, null);
  }

  private PostPaymentRequest valid() {
    return new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "012");
  }

  private List<String> invalidFields(PostPaymentRequest request) {
    return validate(request).stream().map(FieldError::field).toList();
  }

  @Test
  void acceptsAValidRequest() {
    assertThat(validate(valid())).isEmpty();
  }

  @Test
  void rejectsMissingCardNumber() {
    assertThat(invalidFields(new PostPaymentRequest(null, 6, 2030, "GBP", 100, "012")))
        .containsExactly("card_number");
  }

  @Test
  void rejectsCardNumberShorterThan14Digits() {
    assertThat(invalidFields(new PostPaymentRequest("1234567890123", 6, 2030, "GBP", 100, "012")))
        .containsExactly("card_number");
  }

  @Test
  void rejectsCardNumberLongerThan19Digits() {
    assertThat(invalidFields(new PostPaymentRequest("12345678901234567890", 6, 2030, "GBP", 100, "012")))
        .containsExactly("card_number");
  }

  @Test
  void rejectsNonDigitCardNumber() {
    assertThat(invalidFields(new PostPaymentRequest("2222 4053 4324 88", 6, 2030, "GBP", 100, "012")))
        .containsExactly("card_number");
  }

  @Test
  void acceptsCardNumberOf14And19Digits() {
    assertThat(validate(new PostPaymentRequest("12345678901234", 6, 2030, "GBP", 100, "012"))).isEmpty();
    assertThat(validate(new PostPaymentRequest("1234567890123456789", 6, 2030, "GBP", 100, "012"))).isEmpty();
  }

  @Test
  void rejectsMissingExpiryMonth() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", null, 2030, "GBP", 100, "012")))
        .containsExactly("expiry_month");
  }

  @Test
  void rejectsExpiryMonthZero() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 0, 2031, "GBP", 100, "012")))
        .containsExactly("expiry_month");
  }

  @Test
  void rejectsExpiryMonth13() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 13, 2031, "GBP", 100, "012")))
        .containsExactly("expiry_month");
  }

  @Test
  void rejectsMissingExpiryYear() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, null, "GBP", 100, "012")))
        .containsExactly("expiry_year");
  }

  @Test
  void acceptsCardExpiringInTheCurrentMonth() {
    assertThat(validate(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "012")))
        .isEmpty();
  }

  @Test
  void rejectsCardExpiredInThePreviousMonth() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 5, 2030, "GBP", 100, "012")))
        .containsExactly("expiry_date");
  }

  @Test
  void rejectsCardExpiredInAPreviousYear() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 12, 2029, "GBP", 100, "012")))
        .containsExactly("expiry_date");
  }

  @Test
  void rejectsMissingCurrency() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, null, 100, "012")))
        .containsExactly("currency");
  }

  @Test
  void rejectsUnsupportedCurrency() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "JPY", 100, "012")))
        .containsExactly("currency");
  }

  @Test
  void rejectsLowercaseCurrency() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "gbp", 100, "012")))
        .containsExactly("currency");
  }

  @Test
  void acceptsGbpEurAndUsd() {
    for (String currency : List.of("GBP", "EUR", "USD")) {
      assertThat(validate(new PostPaymentRequest("2222405343248877", 6, 2030, currency, 100, "012")))
          .isEmpty();
    }
  }

  @Test
  void rejectsMissingAmount() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", null, "012")))
        .containsExactly("amount");
  }

  @Test
  void rejectsZeroAmount() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 0, "012")))
        .containsExactly("amount");
  }

  @Test
  void rejectsNegativeAmount() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", -5, "012")))
        .containsExactly("amount");
  }

  @Test
  void acceptsAmountOfOne() {
    assertThat(validate(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 1, "012")))
        .isEmpty();
  }

  @Test
  void rejectsMissingCvv() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, null)))
        .containsExactly("cvv");
  }

  @Test
  void rejectsCvvShorterThan3Digits() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "12")))
        .containsExactly("cvv");
  }

  @Test
  void rejectsCvvLongerThan4Digits() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "12345")))
        .containsExactly("cvv");
  }

  @Test
  void rejectsNonDigitCvv() {
    assertThat(invalidFields(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "12a")))
        .containsExactly("cvv");
  }

  @Test
  void acceptsCvvOf3And4DigitsWithLeadingZeros() {
    assertThat(validate(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "007"))).isEmpty();
    assertThat(validate(new PostPaymentRequest("2222405343248877", 6, 2030, "GBP", 100, "0007"))).isEmpty();
  }

  @Test
  void collectsEveryFailingField() {
    assertThat(invalidFields(new PostPaymentRequest(null, null, null, null, null, null)))
        .containsExactly("card_number", "expiry_month", "expiry_year", "currency", "amount", "cvv");
  }

  @Test
  void errorMessagesNeverContainTheSubmittedValues() {
    PostPaymentRequest request = new PostPaymentRequest("1234567890", 6, 2030, "gbp", 100, "98x");

    String messages = validate(request).toString();

    assertThat(messages).doesNotContain("1234567890").doesNotContain("98x");
  }
}
