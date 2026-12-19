package com.checkout.payment.gateway.service;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.model.BankPaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class BankClientTest {

  private static final String FAKE_CARD_ODD = "2222405343248877";

  @Test
  void sendsBankSnakeCaseFieldsWithZeroPaddedExpiryAndCvv() {
    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer bank = MockRestServiceServer.bindTo(restTemplate).build();
    BankClient bankClient = new BankClient(restTemplate, "http://localhost:8080");
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andExpect(jsonPath("$.card_number").value(FAKE_CARD_ODD))
        .andExpect(jsonPath("$.expiry_date").value("04/2030"))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100))
        .andExpect(jsonPath("$.cvv").value("012"))
        .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"abc\"}",
            MediaType.APPLICATION_JSON));

    bankClient.authorize(new BankPaymentRequest(FAKE_CARD_ODD, "04/2030", "GBP", 100, "012"));

    bank.verify();
  }
}
