package com.checkout.payment.gateway.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BankPaymentRequestTest {

  private final BankPaymentRequest bankRequest =
      BankPaymentRequest.from(new PostPaymentRequest("2222405343248877", 4, 2030, "GBP", 100, "012"));

  @Test
  void padsTheExpiryMonthToTwoDigits() {
    assertThat(bankRequest.expiryDate()).isEqualTo("04/2030");
  }

  @Test
  void keepsTheLeadingZerosOfTheCvv() {
    assertThat(bankRequest.cvv()).isEqualTo("012");
  }
}
