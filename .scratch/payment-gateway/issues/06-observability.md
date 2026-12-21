# 06: Observability

**What to build:** An operator can see what the gateway is doing: one log line per payment outcome, a request id on every log line, the right log level for each bank failure, a health endpoint, and a couple of metrics. Kept minimal.

**Blocked by:** 04: Bank failures.

**Status:** ready-for-agent

- [ ] One structured log line per payment outcome with payment id (when there is one), outcome (`Authorized`, `Declined`, `Rejected`, bank failure) and bank call latency; never card data
- [ ] Actuator health is available, and only the endpoints needed are exposed: `management.endpoints.web.exposure.include=health,metrics`
- [ ] **Request id on every log line:** a `OncePerRequestFilter` takes the merchant's `X-Request-Id` header if present and well formed (e.g. up to 64 characters of `[A-Za-z0-9-]`, otherwise ignored, to avoid log injection), or generates a UUID. It puts the id in the MDC, returns it in the `X-Request-Id` response header, and clears the MDC in a `finally`. The log pattern prints it (e.g. `logging.pattern.level=%5p [%X{requestId}]`). Tests: the header is echoed, generated when missing, and replaced when malformed
- [ ] **Log levels for bank failures:** bank unavailable (`502`: bank `503`, unusable response, refused connection) is `WARN`; outcome unknown (`504`) is `ERROR`, because money may have moved without the gateway knowing; a bank `4xx` is `ERROR`, because it means the gateway sent a bad request (it already validated). The merchant still gets the same `502`/`504`
- [ ] **Bank failure logs say what happened:** besides the fixed message they include the cause's class and, when there is one, the bank's HTTP status. No card data (the exceptions carry the bank URL and body, never the request)
- [ ] **Unexpected errors are diagnosable:** the catch-all `500` handler logs the exception class and where it was thrown (the top few stack frames, e.g. from `ex.getStackTrace()`), but never `getMessage()`. Passing the exception to the logger (`LOG.error("…", ex)`) is not enough, because the printed stack trace starts with the message, and messages such as `NumberFormatException: For input string: …` can contain submitted values. The `request_id` on the line ties it to the request
- [ ] **Framework errors keep their status:** a test shows that the catch-all handler doesn't turn client errors into `500`, e.g. `POST /payments` with `Content-Type: text/plain` returns `415` with the standard error shape
- [ ] Skeleton leftover: the `LOG.debug("Requesting access to to payment…")` line in `PaymentGatewayService` is fixed or removed
- [ ] Micrometer metrics: one counter `payments` with a tag `outcome` whose values are `authorized`, `declined`, `rejected`, `bank_unavailable` and `bank_outcome_unknown`, plus a timer for the bank call duration. The last three are counted too, even though those requests end with an exception. An idempotent replay is not counted again: the counter measures attempts that reached a decision, not responses sent. No Prometheus registry: the metrics are read on `/actuator/metrics`
- [ ] Tags only take values from that small fixed set: never a payment id, an idempotency key or card data (keeps cardinality low and the metrics free of sensitive data)
- [ ] Tests check that each of the five outcomes increments its own counter (one parameterised test is enough) and that the log line contains no card number or CVV
- [ ] README gets a short "Alerting (not implemented)" note in plain words, no PromQL: the app exposes the counters, a monitoring system would scrape them and own the alert rules, e.g. a decline rate well above its usual level (relative, with a minimum volume, not a fixed threshold), any `bank_outcome_unknown`, and no traffic for a while; plus how to read the metrics with `curl`
- [ ] New dependency (`spring-boot-starter-actuator`) justified in one line in the commit message or README
- [ ] `./gradlew test` is green with the simulator stopped; committed locally
