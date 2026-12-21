package com.checkout.payment.gateway.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RequestToStringTest {

  @Test
  void postPaymentRequestToStringHasNoCardData() {
    var request = new PostPaymentRequest("2222405343248877", 4, 2030, "GBP", 100, "123");

    assertThat(request.toString()).doesNotContain("2222405343248877").doesNotContain("123");
  }

  @Test
  void bankPaymentRequestToStringHasNoCardData() {
    var request = new BankPaymentRequest("2222405343248877", "04/2030", "GBP", 100, "987");

    assertThat(request.toString()).doesNotContain("2222405343248877").doesNotContain("987");
  }
}
