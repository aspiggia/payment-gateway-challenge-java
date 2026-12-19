# 06: Observability

**What to build:** An operator can see what the gateway is doing: one log line per payment outcome, a request id on every log line, the right log level for each bank failure, a health endpoint, and a couple of metrics. Kept minimal.

**Blocked by:** 04: Bank failures.

**Status:** ready-for-agent

- [ ] One structured log line per payment outcome with payment id (when there is one), outcome (`Authorized`, `Declined`, `Rejected`, bank failure) and bank call latency; never card data
- [ ] Actuator health is available, and only the endpoints needed are exposed
- [ ] **Request id on every log line:** a `OncePerRequestFilter` takes the merchant's `X-Request-Id` header if present and well formed (e.g. up to 64 characters of `[A-Za-z0-9-]`, otherwise ignored, to avoid log injection), or generates a UUID. It puts the id in the MDC, returns it in the `X-Request-Id` response header, and clears the MDC in a `finally`. The log pattern prints it (e.g. `logging.pattern.level=%5p [%X{requestId}]`). Tests: the header is echoed, generated when missing, and replaced when malformed
- [ ] **Log levels for bank failures:** bank unavailable (`502`: bank `503`, unusable response, refused connection) is `WARN`; outcome unknown (`504`) is `ERROR`, because money may have moved without the gateway knowing; a bank `4xx` is `ERROR`, because it means the gateway sent a bad request (it already validated). The merchant still gets the same `502`/`504`
- [ ] **Bank failure logs say what happened:** besides the fixed message they include the cause's class and, when there is one, the bank's HTTP status. No card data (the exceptions carry the bank URL and body, never the request)
- [ ] Skeleton leftover: the `LOG.debug("Requesting access to to payment…")` line in `PaymentGatewayService` is fixed or removed
- [ ] Micrometer metrics: a counter of payments by status/outcome and a timer for the bank call duration
- [ ] Tests check that a payment increments the right counter and that the log line contains no card number or CVV
- [ ] New dependency (`spring-boot-starter-actuator`) justified in one line in the commit message or README
- [ ] `./gradlew test` is green with the simulator stopped; committed locally
