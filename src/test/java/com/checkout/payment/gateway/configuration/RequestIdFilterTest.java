package com.checkout.payment.gateway.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

  private final RequestIdFilter filter = new RequestIdFilter();
  private final MockHttpServletRequest request = new MockHttpServletRequest();
  private final MockHttpServletResponse response = new MockHttpServletResponse();

  @Test
  void requestIdIsInTheMdcInsideTheChainAndGoneAfterwards() throws Exception {
    request.addHeader("X-Request-Id", "abc-1");
    AtomicReference<String> seen = new AtomicReference<>();
    FilterChain chain = (req, res) -> seen.set(MDC.get("requestId"));

    filter.doFilter(request, response, chain);

    assertThat(seen.get()).isEqualTo("abc-1");
    assertThat(MDC.get("requestId")).isNull();
  }

  @Test
  void mdcIsClearedEvenWhenTheChainThrows() {
    FilterChain chain = (req, res) -> {
      throw new IllegalStateException("boom");
    };

    assertThatThrownBy(() -> filter.doFilter(request, response, chain))
        .isInstanceOf(IllegalStateException.class);

    assertThat(MDC.get("requestId")).isNull();
  }
}
