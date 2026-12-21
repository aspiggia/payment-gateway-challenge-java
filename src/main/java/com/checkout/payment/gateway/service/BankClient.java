package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.exception.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.BankPaymentRequest;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import java.net.ConnectException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

/** Calls the acquiring bank once per payment; no retries (see ADR 0002). */
@Component
public class BankClient {

  private final RestTemplate restTemplate;
  private final String bankUrl;

  public BankClient(RestTemplate restTemplate, @Value("${bank.url}") String bankUrl) {
    this.restTemplate = restTemplate;
    this.bankUrl = bankUrl;
  }

  public BankPaymentResponse authorize(BankPaymentRequest request) {
    BankPaymentResponse response;
    try {
      response = restTemplate.postForObject(bankUrl + "/payments", request, BankPaymentResponse.class);
    } catch (ResourceAccessException ex) {
      throw classifyIoFailure(ex);
    } catch (RestClientResponseException ex) {
      throw new BankUnavailableException("Bank returned an error status", ex,
          ex.getStatusCode().value());
    } catch (RestClientException ex) {
      // Only an unreadable 2xx body gets here (error statuses are caught above): the bank answered 200, so it may have charged the card.
      throw new BankOutcomeUnknownException("Bank returned an unreadable response, outcome unknown", ex);
    }
    if (response == null || response.authorized() == null) {
      throw new BankOutcomeUnknownException("Bank response has no authorized field, outcome unknown");
    }
    return response;
  }

  // Only a refused connection proves the request was never sent; any other I/O failure is unknown.
  private RuntimeException classifyIoFailure(ResourceAccessException ex) {
    if (ex.getCause() instanceof ConnectException) {
      return new BankUnavailableException("Bank connection refused", ex);
    }
    return new BankOutcomeUnknownException("Bank call failed, outcome unknown", ex);
  }
}
