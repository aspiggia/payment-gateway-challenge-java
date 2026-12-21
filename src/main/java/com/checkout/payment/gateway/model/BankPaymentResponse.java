package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BankPaymentResponse(
    Boolean authorized,
    @JsonProperty("authorization_code") String authorizationCode) {
}
