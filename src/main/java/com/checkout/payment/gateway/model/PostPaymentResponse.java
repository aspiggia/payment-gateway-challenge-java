package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import java.util.UUID;

/** The API view of a Payment, returned by both POST and GET. Never carries the authorization code. */
public record PostPaymentResponse(
    UUID id,
    PaymentStatus status,
    String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    String currency,
    int amount) {

  public static PostPaymentResponse from(Payment payment) {
    return new PostPaymentResponse(payment.id(), payment.status(), payment.cardNumberLastFour(),
        payment.expiryMonth(), payment.expiryYear(), payment.currency(), payment.amount());
  }
}
