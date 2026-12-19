package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.exception.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.BankPaymentRequest;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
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

  private MockRestServiceServer bank;
  private BankClient bankClient;

  @BeforeEach
  void setUpBank() {
    RestTemplate restTemplate = new RestTemplate();
    bank = MockRestServiceServer.bindTo(restTemplate).build();
    bankClient = new BankClient(restTemplate, "http://localhost:8080");
  }

  private void bankAnswersOnce(ResponseCreator response) {
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments")).andRespond(response);
  }

  private void callBank() {
    bankClient.authorize(new BankPaymentRequest(FAKE_CARD_ODD, "04/2030", "GBP", 100, "012"));
  }

  @Test
  void bank503IsBankUnavailable() {
    bankAnswersOnce(withServiceUnavailable());

    assertThatThrownBy(this::callBank).isInstanceOf(BankUnavailableException.class);
    bank.verify();
  }

  @Test
  void bank400IsBankUnavailable() {
    bankAnswersOnce(withBadRequest());

    assertThatThrownBy(this::callBank).isInstanceOf(BankUnavailableException.class);
    bank.verify();
  }

  @Test
  void unparseableBankBodyIsBankUnavailable() {
    bankAnswersOnce(withSuccess("not json", MediaType.APPLICATION_JSON));

    assertThatThrownBy(this::callBank).isInstanceOf(BankUnavailableException.class);
    bank.verify();
  }

  @Test
  void bankResponseWithoutAuthorizedFieldIsBankUnavailable() {
    bankAnswersOnce(withSuccess("{\"authorization_code\":\"abc\"}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(this::callBank).isInstanceOf(BankUnavailableException.class);
    bank.verify();
  }

  @Test
  void readTimeoutIsOutcomeUnknown() {
    bankAnswersOnce(withException(new SocketTimeoutException()));

    assertThatThrownBy(this::callBank).isInstanceOf(BankOutcomeUnknownException.class);
    bank.verify();
  }

  @Test
  void connectionResetIsOutcomeUnknown() {
    bankAnswersOnce(withException(new SocketException("Connection reset")));

    assertThatThrownBy(this::callBank).isInstanceOf(BankOutcomeUnknownException.class);
    bank.verify();
  }

  @Test
  void refusedConnectionIsBankUnavailable() {
    bankAnswersOnce(withException(new ConnectException()));

    assertThatThrownBy(this::callBank).isInstanceOf(BankUnavailableException.class);
    bank.verify();
  }
}
