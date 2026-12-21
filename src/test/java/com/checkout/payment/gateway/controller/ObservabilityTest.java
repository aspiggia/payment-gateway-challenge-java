package com.checkout.payment.gateway.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.MeterRegistry;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.client.RestTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ObservabilityTest {

  private static final String CARD = "2222405343248877";
  private static final String CVV = "987";
  private static final String BODY = """
      {"card_number":"%s","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"%s"}
      """.formatted(CARD, CVV);

  @Autowired
  private MockMvc mvc;
  @Autowired
  private RestTemplate restTemplate;
  @Autowired
  private MeterRegistry registry;

  private MockRestServiceServer bank;

  @BeforeEach
  void setUp() {
    bank = MockRestServiceServer.bindTo(restTemplate).build();
  }

  private ResultActions post(String body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post("/payments")
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private double count(String outcome) {
    var counter = registry.find("payments").tag("outcome", outcome).counter();
    return counter == null ? 0 : counter.count();
  }

  @ParameterizedTest
  @CsvSource({"authorized", "declined", "rejected", "bank_unavailable", "bank_outcome_unknown"})
  void eachOutcomeIncrementsItsOwnCounter(String outcome) throws Exception {
    double before = count(outcome);
    switch (outcome) {
      case "authorized" -> bank.expect(requestTo("http://localhost:8080/payments"))
          .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"a\"}", MediaType.APPLICATION_JSON));
      case "declined" -> bank.expect(requestTo("http://localhost:8080/payments"))
          .andRespond(withSuccess("{\"authorized\":false,\"authorization_code\":\"\"}", MediaType.APPLICATION_JSON));
      case "bank_unavailable" -> bank.expect(requestTo("http://localhost:8080/payments"))
          .andRespond(withServiceUnavailable());
      case "bank_outcome_unknown" -> bank.expect(requestTo("http://localhost:8080/payments"))
          .andRespond(withException(new SocketTimeoutException()));
      default -> { }
    }

    post(outcome.equals("rejected") ? "{\"card_number\":\"1\"}" : BODY);

    assertThat(count(outcome)).isEqualTo(before + 1);
  }

  @Test
  void timesTheBankCall() throws Exception {
    long before = registry.timer("bank.call.duration").count();
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"a\"}", MediaType.APPLICATION_JSON));

    post(BODY);

    assertThat(registry.timer("bank.call.duration").count()).isEqualTo(before + 1);
  }

  @Test
  void outcomeLogLineHasPaymentIdAndLatencyButNoCardData(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(withSuccess("{\"authorized\":true,\"authorization_code\":\"a\"}", MediaType.APPLICATION_JSON));

    post(BODY);

    assertThat(output.getOut()).contains("outcome=Authorized").contains("payment_id=")
        .contains("bank_latency_ms=").doesNotContain(CARD).doesNotContain(CVV);
  }

  @Test
  void bankUnavailableIsLoggedAsWarnWithCauseAndBankStatus(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments")).andRespond(withServiceUnavailable());

    post(BODY).andExpect(status().isBadGateway());

    assertThat(output.getOut()).containsPattern("WARN.*Bank unavailable.*bank_status=503")
        .contains("cause=").doesNotContain(CARD).doesNotContain(CVV);
  }

  @Test
  void bankOutcomeUnknownIsLoggedAsError(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(withException(new SocketTimeoutException()));

    post(BODY).andExpect(status().isGatewayTimeout());

    assertThat(output.getOut()).containsPattern("ERROR.*Bank outcome unknown.*cause=java.net.SocketTimeoutException");
  }

  @Test
  void refusedConnectionIsLoggedWithConnectException(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(withException(new java.net.ConnectException()));

    post(BODY).andExpect(status().isBadGateway());

    assertThat(output.getOut()).contains("cause=java.net.ConnectException")
        .doesNotContain("ResourceAccessException");
  }

  @Test
  void connectionResetIsLoggedWithSocketException(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(withException(new java.net.SocketException()));

    post(BODY).andExpect(status().isGatewayTimeout());

    assertThat(output.getOut()).contains("cause=java.net.SocketException")
        .doesNotContain("ResourceAccessException");
  }

  @Test
  void validationFailureAndUnreadableBodyEachCountOneRejected() throws Exception {
    double before = count("rejected");

    post("{\"card_number\":\"1\"}").andExpect(status().isBadRequest());
    post("not json").andExpect(status().isBadRequest());

    assertThat(count("rejected")).isEqualTo(before + 2);
  }

  @Test
  void bank4xxIsLoggedAsErrorButMerchantStillGets502(CapturedOutput output) throws Exception {
    bank.expect(requestTo("http://localhost:8080/payments"))
        .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest());

    post(BODY).andExpect(status().isBadGateway());

    assertThat(output.getOut()).containsPattern("ERROR.*Bank rejected the gateway request.*bank_status=400");
  }

  @Test
  void echoesAWellFormedRequestIdAndPutsItOnTheLogLine(CapturedOutput output) throws Exception {
    mvc.perform(MockMvcRequestBuilders.post("/payments").header("X-Request-Id", "abc-123")
            .contentType(MediaType.APPLICATION_JSON).content("{\"card_number\":\"1\"}"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
            .header().string("X-Request-Id", "abc-123"));

    assertThat(output.getOut()).contains("[abc-123]");
  }

  @Test
  void generatesARequestIdWhenMissing() throws Exception {
    String id = post("{}").andReturn().getResponse().getHeader("X-Request-Id");

    assertThat(id).matches("[0-9a-f-]{36}");
  }

  @Test
  void replacesAMalformedRequestId() throws Exception {
    String id = mvc.perform(MockMvcRequestBuilders.get("/actuator/health").header("X-Request-Id", "bad id\nforged"))
        .andReturn().getResponse().getHeader("X-Request-Id");

    assertThat(id).matches("[0-9a-f-]{36}");
  }

  @Test
  void replacesAnOverlongRequestId() throws Exception {
    String id = mvc.perform(MockMvcRequestBuilders.get("/actuator/health").header("X-Request-Id", "a".repeat(65)))
        .andReturn().getResponse().getHeader("X-Request-Id");

    assertThat(id).matches("[0-9a-f-]{36}");
  }

  @Test
  void unexpectedErrorLogsClassAndLocationButNotTheMessage(CapturedOutput output) {
    var handler = new com.checkout.payment.gateway.exception.CommonExceptionHandler(registry);

    var response = handler.handleUnexpected(new NumberFormatException("For input string: " + CARD));

    assertThat(response.getStatusCode().value()).isEqualTo(500);
    assertThat(output.getOut()).contains("Unexpected error: java.lang.NumberFormatException at")
        .contains("ObservabilityTest").doesNotContain(CARD);
  }

  @Test
  void exposesHealthAndMetricsOnly() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/actuator/health")).andExpect(status().isOk());
    mvc.perform(MockMvcRequestBuilders.get("/actuator/metrics/payments")).andExpect(status().isOk());
    mvc.perform(MockMvcRequestBuilders.get("/actuator/env")).andExpect(status().isNotFound());
  }
}
