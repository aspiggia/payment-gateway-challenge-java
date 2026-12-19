package com.checkout.payment.gateway.controller;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.client.RestTemplate;

@SpringBootTest
@AutoConfigureMockMvc
class IdempotentPaymentsTest {

  private static final String AUTHORIZED = "{\"authorized\":true,\"authorization_code\":\"abc\"}";
  private static final String CARD = "2222405343248877";
  private static final String OTHER_CARD = "2222405343248111";

  @Autowired
  private MockMvc mvc;
  @Autowired
  private RestTemplate restTemplate;
  @SpyBean
  private PaymentsRepository paymentsRepository;

  private MockRestServiceServer bank;
  private String key;

  @BeforeEach
  void setUp() {
    bank = MockRestServiceServer.bindTo(restTemplate).build();
    key = UUID.randomUUID().toString();
  }

  private String paymentJson(String cardNumber) {
    return """
        {"card_number":"%s","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"012"}
        """.formatted(cardNumber);
  }

  private ResultActions post(String idempotencyKey, String cardNumber) throws Exception {
    var request = MockMvcRequestBuilders.post("/payments").contentType(MediaType.APPLICATION_JSON)
        .content(paymentJson(cardNumber));
    if (idempotencyKey != null) {
      request.header("Idempotency-Key", idempotencyKey);
    }
    return mvc.perform(request);
  }

  private void bankExpects(ExpectedCount count) {
    bank.expect(count, requestTo("http://localhost:8080/payments"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess(AUTHORIZED, MediaType.APPLICATION_JSON));
  }

  @Test
  void replaysTheStoredResponseAndCallsTheBankOnce() throws Exception {
    bankExpects(ExpectedCount.once());

    String first = post(key, CARD).andExpect(status().isCreated()).andReturn()
        .getResponse().getContentAsString();
    var replay = post(key, CARD).andExpect(status().isCreated()).andReturn().getResponse();

    assertThat(replay.getContentAsString()).isEqualTo(first);
    assertThat(replay.getHeader("Location")).startsWith("/payments/");
    bank.verify();
  }

  @Test
  void replayStoresNoSecondPayment() throws Exception {
    bankExpects(ExpectedCount.once());

    post(key, CARD);
    post(key, CARD);

    verify(paymentsRepository, times(1)).add(any(Payment.class));
  }

  @Test
  void answers409ConflictWhenTheSameKeyIsUsedWithADifferentRequest() throws Exception {
    bankExpects(ExpectedCount.once());
    post(key, CARD).andExpect(status().isCreated());

    post(key, OTHER_CARD)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("idempotency_conflict"));
    bank.verify();
  }

  @Test
  void answers409InProgressWhenTheFirstRequestHasNotFinished() throws Exception {
    // The retry arrives while the bank is still answering the first request.
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments"))
        .andRespond(request -> {
          try {
            post(key, CARD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("idempotency_request_in_progress"));
          } catch (Exception e) {
            throw new AssertionError(e);
          }
          return new MockClientHttpResponse(AUTHORIZED.getBytes(), org.springframework.http.HttpStatus.OK) {
            {
              getHeaders().setContentType(MediaType.APPLICATION_JSON);
            }
          };
        });

    post(key, CARD).andExpect(status().isCreated());
    bank.verify();
  }

  @Test
  void replaysAStoredBankFailureWithoutCallingTheBankAgain() throws Exception {
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments"))
        .andRespond(withServiceUnavailable());

    post(key, CARD).andExpect(status().isBadGateway());
    post(key, CARD)
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("bank_unavailable"));
    bank.verify();
  }

  @Test
  void aNewKeyMakesANewAttemptAfterAStoredFailure() throws Exception {
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments"))
        .andRespond(withServiceUnavailable());
    post(key, CARD).andExpect(status().isBadGateway());
    bankExpects(ExpectedCount.once());

    post(UUID.randomUUID().toString(), CARD).andExpect(status().isCreated());
    bank.verify();
  }

  @Test
  void storesAnUnexpectedFailureAndReplaysItAs500() throws Exception {
    bankExpects(ExpectedCount.once());
    doThrow(new IllegalStateException("boom")).when(paymentsRepository).add(any(Payment.class));

    post(key, CARD)
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("internal_error"));
    post(key, CARD)
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("internal_error"));
    bank.verify();
  }

  @Test
  void aRejectedRequestDoesNotReserveTheKey() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/payments").header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content(paymentJson("123")))
        .andExpect(status().isBadRequest());
    bankExpects(ExpectedCount.once());

    post(key, CARD).andExpect(status().isCreated());
    bank.verify();
  }

  @Test
  void rejectsABlankIdempotencyKey() throws Exception {
    post("  ", CARD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
  }

  @Test
  void rejectsAnIdempotencyKeyLongerThan255Characters() throws Exception {
    post("k".repeat(256), CARD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
  }

  @Test
  void withoutTheHeaderEveryRequestIsANewPayment() throws Exception {
    bankExpects(ExpectedCount.twice());

    post(null, CARD).andExpect(status().isCreated());
    post(null, CARD).andExpect(status().isCreated());

    bank.verify();
    verify(paymentsRepository, times(2)).add(any(Payment.class));
  }
}
