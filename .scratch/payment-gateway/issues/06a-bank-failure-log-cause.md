# 06a: Ticket 06 review fixes

**What to build:** The bank failure log lines added in ticket 06 print the class of the exception's direct cause. For I/O failures that is `RestTemplate`'s generic wrapper `ResourceAccessException`, so a timeout, a refused connection and a connection reset all log the same class, although the gateway treats them differently (`504` vs `502`). The log must show the most specific cause instead. The review also found that some rejected requests are not counted, and a stale comment.

**Blocked by:** 06: Observability.

**Status:** ready-for-agent

- [ ] In `CommonExceptionHandler`, both bank failure handlers log the class of the most specific cause, using Spring's `NestedExceptionUtils.getMostSpecificCause(ex)` (in `spring-core`, no new dependency). Only the class name is logged, never the message (messages can carry the bank URL or body)
- [ ] When there is no cause (e.g. "bank response has no authorized field"), the log keeps showing that there is none, as today
- [ ] The log assertions are updated: a read timeout logs `java.net.SocketTimeoutException`, a refused connection logs `java.net.ConnectException`, a connection reset logs `java.net.SocketException`; none logs `ResourceAccessException`
- [ ] **Every Rejected is counted and logged.** Today `countOutcome("rejected")` is only called in the service, so requests rejected by `handleUnreadableBody` (invalid JSON, wrong-typed field such as `"amount": 10.5`) return `400 Rejected` without incrementing `payments{outcome="rejected"}` and without a log line. Count and log them there too, with the same log line as the other rejections (no submitted values). A test covers both cases: a validation failure and an unreadable body each increment the `rejected` counter once
- [ ] **Stale comment in `BankClient`:** the `catch (RestClientException ex)` comment still says "Bank 4xx/5xx or an unreadable body", but bank error statuses are now caught by the `RestClientResponseException` branch above it. Reword it to say it only covers an unreadable body
- [ ] **Test in the right class:** `unsupportedContentTypeStaysA415WithTheStandardErrorShape` moves from `ObservabilityTest` to `PaymentGatewayControllerTest`; it is about the error contract, not logs or metrics
- [ ] **`RequestIdFilter` clears the MDC, tested:** a unit test of the filter on its own (no Spring context), with `MockHttpServletRequest`, `MockHttpServletResponse` and a `FilterChain` lambda that reads `MDC.get("requestId")`. It checks that the id is in the MDC inside the chain and gone after `doFilter`, both when the chain completes and when it throws (the reason for the `finally`: Tomcat reuses threads, so a leftover id would end up on the next request's log lines)
- [ ] **`RequestIdFilter` runs first:** annotated `@Order(Ordered.HIGHEST_PRECEDENCE)`, so the request id is in the MDC before any other filter runs. Without it the filter is registered with the lowest precedence, after Spring's own filters
- [ ] No change to status codes, response bodies or log levels
- [ ] `./gradlew test` is green with the simulator stopped; one commit, `fix: ticket 06 review fixes (ticket 06a)`, listing the fixes in the body
