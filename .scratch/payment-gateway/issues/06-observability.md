# 06: Observability

**What to build:** An operator can see what the gateway is doing: one log line per payment outcome, a health endpoint, and a couple of metrics. Kept minimal.

**Blocked by:** 04: Bank failures.

**Status:** ready-for-agent

- [ ] One structured log line per payment outcome with payment id (when there is one), outcome (`Authorized`, `Declined`, `Rejected`, bank failure) and bank call latency; never card data
- [ ] Actuator health is available, and only the endpoints needed are exposed
- [ ] Micrometer metrics: a counter of payments by status/outcome and a timer for the bank call duration
- [ ] Tests check that a payment increments the right counter and that the log line contains no card number or CVV
- [ ] New dependency (`spring-boot-starter-actuator`) justified in one line in the commit message or README
- [ ] `./gradlew test` is green with the simulator stopped; committed locally
