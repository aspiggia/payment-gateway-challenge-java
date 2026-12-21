package com.checkout.payment.gateway.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@Tag("e2e")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PaymentGatewayEndToEndTest {

  private static final String AUTHORIZED_CARD = "2222405343248877";
  private static final String DECLINED_CARD = "2222405343248112";
  private static final String BANK_ERROR_CARD = "2222405343248870";

  @Autowired
  private TestRestTemplate gateway;

  @BeforeAll
  static void bankSimulatorIsRunning() {
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress("localhost", 8080), 1000);
    } catch (IOException e) {
      fail("Bank simulator not reachable on localhost:8080. Run: docker compose up bank_simulator");
    }
  }

  @Test
  void processesPaymentsAgainstTheRealBankSimulator() {
    ResponseEntity<Map> authorized = post(AUTHORIZED_CARD);
    assertThat(authorized.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(authorized.getBody()).containsEntry("status", "Authorized")
        .containsEntry("card_number_last_four", "8877");

    ResponseEntity<Map> retrieved = gateway.getForEntity(
        authorized.getHeaders().getLocation(), Map.class);
    assertThat(retrieved.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(retrieved.getBody()).containsEntry("status", "Authorized");

    ResponseEntity<Map> declined = post(DECLINED_CARD);
    assertThat(declined.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(declined.getBody()).containsEntry("status", "Declined");

    assertThat(post(BANK_ERROR_CARD).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
  }

  private ResponseEntity<Map> post(String cardNumber) {
    Map<String, Object> body = Map.of("card_number", cardNumber, "expiry_month", 4,
        "expiry_year", 2030, "currency", "GBP", "amount", 100, "cvv", "123");
    return gateway.postForEntity("/payments", body, Map.class);
  }
}
