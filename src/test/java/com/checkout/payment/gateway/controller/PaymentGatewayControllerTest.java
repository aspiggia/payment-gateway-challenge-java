package com.checkout.payment.gateway.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.client.RestTemplate;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  private static final String FAKE_CARD_ODD = "2222405343248877";
  private static final String FAKE_CARD_EVEN = "2222405343248112";

  @Autowired
  private MockMvc mvc;
  @org.springframework.boot.test.mock.mockito.SpyBean
  PaymentsRepository paymentsRepository;
  @Autowired
  RestTemplate restTemplate;

  private MockRestServiceServer bank;

  @BeforeEach
  void mockBank() {
    bank = MockRestServiceServer.bindTo(restTemplate).build();
  }

  private String paymentJson(String cardNumber) {
    return """
        {"card_number":"%s","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"012"}
        """.formatted(cardNumber);
  }

  private void bankAnswers(String body) {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
  }

  @Test
  void authorizesPaymentWhenBankAuthorizes() throws Exception {
    bankAnswers("{\"authorized\":true,\"authorization_code\":\"abc\"}");

    mvc.perform(MockMvcRequestBuilders.post("/payments").contentType(MediaType.APPLICATION_JSON)
            .content(paymentJson(FAKE_CARD_ODD)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").exists())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.expiry_month").value(4))
        .andExpect(jsonPath("$.expiry_year").value(2030))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100));
  }

  @Test
  void pointsLocationHeaderAtTheCreatedPayment() throws Exception {
    bankAnswers("{\"authorized\":true,\"authorization_code\":\"abc\"}");

    String body = mvc.perform(MockMvcRequestBuilders.post("/payments")
            .contentType(MediaType.APPLICATION_JSON).content(paymentJson(FAKE_CARD_ODD)))
        .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern("/payments/[0-9a-f-]{36}")))
        .andReturn().getResponse().getContentAsString();

    assertThat(body).contains("\"id\"");
  }

  @Test
  void declinesPaymentWhenBankDeclines() throws Exception {
    bankAnswers("{\"authorized\":false,\"authorization_code\":\"\"}");

    mvc.perform(MockMvcRequestBuilders.post("/payments").contentType(MediaType.APPLICATION_JSON)
            .content(paymentJson(FAKE_CARD_EVEN)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void responseHasOnlyTheSevenDocumentedFields() throws Exception {
    bankAnswers("{\"authorized\":true,\"authorization_code\":\"secret-code\"}");

    mvc.perform(MockMvcRequestBuilders.post("/payments").contentType(MediaType.APPLICATION_JSON)
            .content(paymentJson(FAKE_CARD_ODD)))
        .andExpect(jsonPath("$.length()").value(7))
        .andExpect(jsonPath("$.authorization_code").doesNotExist())
        .andExpect(jsonPath("$.cvv").doesNotExist())
        .andExpect(jsonPath("$.card_number").doesNotExist());
  }

  @Test
  void storesPaymentWithAuthorizationCodeAndNoFullCardNumber() throws Exception {
    bankAnswers("{\"authorized\":true,\"authorization_code\":\"abc\"}");

    String body = mvc.perform(MockMvcRequestBuilders.post("/payments")
            .contentType(MediaType.APPLICATION_JSON).content(paymentJson(FAKE_CARD_ODD)))
        .andReturn().getResponse().getContentAsString();
    UUID id = UUID.fromString(body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));

    Payment stored = paymentsRepository.get(id).orElseThrow();
    assertThat(stored.authorizationCode()).isEqualTo("abc");
    assertThat(stored.toString()).doesNotContain(FAKE_CARD_ODD);
  }

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    Payment payment = new Payment(UUID.randomUUID(), PaymentStatus.AUTHORIZED, "0321", 12, 2030,
        "USD", 10, "code");
    paymentsRepository.add(payment);

    mvc.perform(MockMvcRequestBuilders.get("/payments/" + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("0321"))
        .andExpect(jsonPath("$.expiry_month").value(12))
        .andExpect(jsonPath("$.expiry_year").value(2030))
        .andExpect(jsonPath("$.currency").value("USD"))
        .andExpect(jsonPath("$.amount").value(10));
  }

  @Test
  void returnsPaymentWithoutAuthorizationCodeOrFullCardNumber() throws Exception {
    Payment payment = new Payment(UUID.randomUUID(), PaymentStatus.AUTHORIZED, "8877", 4, 2030,
        "GBP", 100, "secret-code");
    paymentsRepository.add(payment);

    String body = mvc.perform(MockMvcRequestBuilders.get("/payments/" + payment.id()))
        .andExpect(jsonPath("$.length()").value(7))
        .andExpect(jsonPath("$.authorization_code").doesNotExist())
        .andReturn().getResponse().getContentAsString();

    assertThat(body).doesNotContain(FAKE_CARD_ODD).doesNotContain("secret-code");
  }

  @Test
  void returns404WithErrorBodyWhenPaymentDoesNotExist() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/payments/" + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("payment_not_found"))
        .andExpect(jsonPath("$.message").value("Payment not found"))
        .andExpect(jsonPath("$.errors").isEmpty())
        .andExpect(jsonPath("$.status").doesNotExist());
  }

  @Test
  void returns404WhenPaymentIdIsMalformed() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/payments/not-a-uuid"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("payment_not_found"));
  }

  private org.springframework.test.web.servlet.ResultActions post(String json) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post("/payments")
        .contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void rejectsInvalidRequestWithOneEntryPerFailingFieldAndNeverCallsTheBank() throws Exception {
    // no bank expectation: any bank call would fail the test
    post("{\"card_number\":\"123\",\"expiry_month\":4,\"expiry_year\":2030,\"currency\":\"gbp\",\"amount\":100,\"cvv\":\"012\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.code").value("rejected"))
        .andExpect(jsonPath("$.errors.length()").value(2))
        .andExpect(jsonPath("$.errors[0].field").value("card_number"))
        .andExpect(jsonPath("$.errors[1].field").value("currency"));
    bank.verify();
  }

  @Test
  void storesNothingForARejectedRequest() throws Exception {
    org.mockito.Mockito.clearInvocations(paymentsRepository);

    post("{\"card_number\":\"123\"}").andExpect(status().isBadRequest());

    org.mockito.Mockito.verify(paymentsRepository, org.mockito.Mockito.never()).add(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void rejectedResponseNeverEchoesCardNumberOrCvv() throws Exception {
    String body = post("{\"card_number\":\"12345abc\",\"expiry_month\":4,\"expiry_year\":2030,\"currency\":\"GBP\",\"amount\":100,\"cvv\":\"9x9\"}")
        .andReturn().getResponse().getContentAsString();

    assertThat(body).doesNotContain("12345abc").doesNotContain("9x9");
  }

  @Test
  void rejectsBodyThatIsNotJson() throws Exception {
    post("not json").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.code").value("rejected"));
  }

  @Test
  void rejectsFloatAmountInsteadOfTruncatingIt() throws Exception {
    post("{\"card_number\":\"%s\",\"expiry_month\":4,\"expiry_year\":2030,\"currency\":\"GBP\",\"amount\":10.5,\"cvv\":\"012\"}".formatted(FAKE_CARD_ODD))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"));
  }

  @Test
  void rejectsNonNumericAmountWithoutEchoingIt() throws Exception {
    String body = post("{\"card_number\":\"%s\",\"expiry_month\":4,\"expiry_year\":2030,\"currency\":\"GBP\",\"amount\":\"abc\",\"cvv\":\"012\"}".formatted(FAKE_CARD_ODD))
        .andExpect(status().isBadRequest())
        .andReturn().getResponse().getContentAsString();

    assertThat(body).doesNotContain("abc").doesNotContain(FAKE_CARD_ODD);
  }

  @Test
  void returns502WithBankUnavailableCodeAndStoresNothingWhenBankIsDown() throws Exception {
    org.mockito.Mockito.clearInvocations(paymentsRepository);
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments"))
        .andRespond(withServiceUnavailable());

    String body = mvc.perform(MockMvcRequestBuilders.post("/payments")
            .contentType(MediaType.APPLICATION_JSON).content(paymentJson(FAKE_CARD_ODD)))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("bank_unavailable"))
        .andReturn().getResponse().getContentAsString();

    bank.verify();
    assertThat(body).doesNotContain(FAKE_CARD_ODD).doesNotContain("503");
    org.mockito.Mockito.verify(paymentsRepository, org.mockito.Mockito.never()).add(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void returns504WithOutcomeUnknownCodeAndStoresNothingWhenBankTimesOut() throws Exception {
    org.mockito.Mockito.clearInvocations(paymentsRepository);
    bank.expect(ExpectedCount.once(), requestTo("http://localhost:8080/payments"))
        .andRespond(withException(new java.net.SocketTimeoutException()));

    mvc.perform(MockMvcRequestBuilders.post("/payments")
            .contentType(MediaType.APPLICATION_JSON).content(paymentJson(FAKE_CARD_ODD)))
        .andExpect(status().isGatewayTimeout())
        .andExpect(jsonPath("$.code").value("bank_outcome_unknown"));

    bank.verify();
    org.mockito.Mockito.verify(paymentsRepository, org.mockito.Mockito.never()).add(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void unsupportedContentTypeStaysA415WithTheStandardErrorShape() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/payments").contentType(MediaType.TEXT_PLAIN).content("x"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("request_error"));
  }
}
