package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Request body of the bank simulator. The card number and CVV are never printed. */
public record BankPaymentRequest(
    @JsonProperty("card_number") String cardNumber,
    @JsonProperty("expiry_date") String expiryDate,
    String currency,
    int amount,
    String cvv) {

  /** Formats the expiry as MM/yyyy, as the bank expects. */
  public static BankPaymentRequest from(PostPaymentRequest request) {
    String expiryDate = String.format("%02d/%d", request.expiryMonth(), request.expiryYear());
    return new BankPaymentRequest(request.cardNumber(), expiryDate, request.currency(),
        request.amount(), request.cvv());
  }

  @Override
  public String toString() {
    return "BankPaymentRequest{currency=" + currency + ", amount=" + amount + "}";
  }
}
