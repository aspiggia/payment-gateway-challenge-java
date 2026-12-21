# Payment gateway

> Diff against the starter skeleton: [PR #1](https://github.com/aspiggia/payment-gateway-challenge-java/pull/1)

A small REST API that lets a merchant process a card payment through an acquiring bank (simulated) and retrieve it later. `POST /payments` validates the request, calls the bank and stores the result; `GET /payments/{id}` returns a stored payment with the card masked to its last four digits.

## Requirements
- JDK 17
- Docker

## How I used AI

I built this with an AI coding agent, using Matt Pocock's skills, and kept the decisions and the review for myself.

1. **Decisions first.** With `grill-with-docs` I went through the brief interactively and settled every design decision before writing code. The results are the decisions section below, the ADRs in [`docs/adr/`](docs/adr/) and the [`GLOSSARY.md`](GLOSSARY.md).
2. **Tickets.** From those decisions I generated small, ordered tickets in [`.scratch/payment-gateway/issues/`](.scratch/payment-gateway/issues/), each with explicit acceptance criteria.
3. **One ticket at a time.** The agent implemented each ticket following [`CLAUDE.md`](CLAUDE.md) and [`docs/agents/working-agreement.md`](docs/agents/working-agreement.md): test-first for the core logic, no network in unit tests, no card data in logs, one local commit per ticket.
4. **My review after every ticket.** I reviewed the code and tests of each ticket before starting the next. What I found became follow-up tickets (`01a`, `06a`, `08a`, `08b`), for example treating an unreadable `200` from the bank as an unknown outcome rather than a certain decline. The starter skeleton's defects are listed in [`docs/skeleton-review.md`](docs/skeleton-review.md).

## Running it

- **Everything in Docker:** `docker compose up --build` starts the bank simulator and the gateway (port `8090`). The gateway reaches the bank at `http://bank_simulator:8080` via the `BANK_URL` environment variable.
- **Simulator only:** `docker compose up bank_simulator`, then `./gradlew bootRun` (the bank URL defaults to `http://localhost:8080`).
- The two ways can't run at the same time: both use port `8090`.
- Smoke check (a card ending in an odd digit is `Authorized`):

```
curl -i -X POST localhost:8090/payments -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"123"}'
```

## Testing

- `./gradlew test`: unit and API tests. They need no Docker; run them with the simulator stopped.
- `./gradlew e2eTest`: one end-to-end test against the real simulator (odd last digit `Authorized`, even `Declined`, `0` gives `502`). Start the simulator first with `docker compose up bank_simulator`; if it isn't running the test fails with a clear message.

### How it's tested

Tests are layered so that each answers one question, and only the bank's HTTP is ever faked:

- **Core logic, unit tests without Spring** (written test-first; the history shows each `test:` commit before its `feat:`):
  - `PaymentRequestValidatorTest`: every validation rule and its edges, with a fixed `Clock` for expiry (current month valid, previous month expired)
  - `IdempotencyStoreTest`: reserve, complete, replay, and a concurrency test where several threads reserve the same key and only one wins
  - `BankPaymentRequestTest`: the mapping to the bank's format (`04/2030`, CVV leading zero kept)
  - `RequestIdFilterTest`: the request id is in the MDC during the request and cleared afterwards, also when the request fails
- **Contract with the bank:** `BankClientTest` uses `MockRestServiceServer` to check the exact JSON sent and how every bank failure is classified: certain non-charge (`502`) or unknown outcome (`504`).
- **Contract with the merchant:** `PaymentGatewayControllerTest`, `IdempotentPaymentsTest` and `ObservabilityTest` run the whole application (`@SpringBootTest` + MockMvc) with only the bank's HTTP faked. They check status codes, response bodies, error shapes, idempotency, log levels and metrics.
- **End to end:** one test against the real simulator, run separately.

Across all of them, tests assert that no full card number or CVV appears in responses, logs or `toString()`.

## API

Swagger UI: **http://localhost:8090/swagger-ui/index.html**

```
# Create a payment: 201 with a Location header
curl -i -X POST localhost:8090/payments -H 'Content-Type: application/json' \
  -d '{"card_number":"2222405343248877","expiry_month":4,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"123"}'

# Retrieve it, using the id from the response
curl -i localhost:8090/payments/<id>
```

## Design decisions and assumptions

Each line gives the decision, the alternative considered and the reason. Decisions that are hard to reverse have an ADR in [`docs/adr/`](docs/adr/).

### Framework and storage
- **Spring Boot 3.1.5 and `RestTemplate`, as provided.** `RestClient` needs Boot 3.2+; the upgrade isn't worth the risk for this exercise.
- **In-memory repository on a `ConcurrentHashMap`.** The brief allows it, and the bean is a singleton hit by concurrent requests, so a plain `HashMap` isn't safe. It stores a domain object, not the API response DTO, so storage doesn't depend on the API contract.
- **Only the last four card digits are stored.** The full card number and CVV are never stored, logged or echoed in errors.
- **The bank's `authorization_code` is stored but not exposed.** It is the bank's reference for the payment, useful for reconciliation and disputes, and it can't be recovered later. The brief's `POST` and `GET` responses don't list it, so neither returns it. It is empty for declined payments.

### API shape
- **`POST /payments` returns `201 Created` with a `Location: /payments/{id}` header for both `Authorized` and `Declined`.** A Payment was created either way; a decline is a business outcome, not an error. The alternative, `200`, hides that a resource now exists. The paths are plural (`/payments`, `/payments/{id}`), fixing the skeleton's `/payment/{id}`.
- **All JSON fields are snake_case** (`card_number_last_four`, `expiry_month`, error bodies too), set once with `spring.jackson.property-naming-strategy=SNAKE_CASE`. It matches the brief's request fields and the bank simulator, so there is one convention instead of two.
- **One `PaymentResponse` record for POST and GET** (the brief's two response tables are identical), built from the stored `Payment`, so the two can't drift apart.

### Validation and rejected requests
- **Accepted currencies: `GBP`, `EUR`, `USD`** (the brief allows at most 3). Matching is case-sensitive, so `gbp` is rejected.
- **Amount must be ≥ 1 and fit in an `int`.** The brief only says "integer"; zero or negative amounts make no sense for a charge.
- **A card is valid until the end of its expiry month.** The check uses an injected `Clock`: expiring this month is accepted, last month is rejected (reported on the field `expiry_date`). Alternative: reject from the first day of the month; rejected as too strict.
- **No Luhn check.** It isn't in the brief, and it would reject the simulator's own test cards (the simulator looks only at the last digit).
- **Invalid input → `400`, status `Rejected`, the bank is not called, nothing is stored.** The brief defines Rejected as "no payment could be created", so there is no id to retrieve. `Rejected` is a request outcome, not a Payment status (see `GLOSSARY.md`). Invalid JSON or a wrong-typed field (`"amount": 10.5`) is treated the same way, with code `rejected` and an empty `errors` list for unreadable bodies (`accept-float-as-int=false` stops Jackson truncating `10.5` to `10`).

### Error format
- **One error shape for every failure:** `{ "status", "code", "message", "errors": [{ "field", "message" }] }`. It extends the skeleton's `ErrorResponse`. RFC 7807 `ProblemDetail` was considered and rejected as more than this API needs. Messages never contain submitted values.
- **`GET /payments/{id}` returns `404 payment_not_found`** for both unknown and malformed ids; a separate `400` for malformed ids adds a branch for no benefit.

### Calling the bank
- **No automatic retries**, one call per payment. The bank has no idempotency key and no status endpoint, so a retry after a timeout could charge the card twice. See [ADR 0002](docs/adr/0002-no-automatic-retries-to-the-bank.md).
- **Bank failures (refused connection, error status) map to `502 Bad Gateway`; an unknown outcome (timeout, connection reset, unreadable `200`) maps to `504 Gateway Timeout`.** This includes a bank `400`, which means a gateway bug because the gateway has already validated. The merchant never sees the bank's own status code.
- **Only a refused connection or a bank error status is a certain non-charge; whenever the request may have reached the bank and there is no usable answer (timeout, connection reset, unreadable `200`), the outcome is unknown.** A `ConnectException` means the request was never sent, so it is `502`. A read timeout, a connect timeout or a connection reset after sending could mean the bank processed the payment, so they are `504`. A connect timeout is reported with the same exception as a read timeout, and telling them apart by message would be fragile.
- **Timeouts: 2 s connect, 5 s read** (`bank.connect-timeout`, `bank.read-timeout`, overridable with environment variables). The skeleton's 10 s is too long for a payment call.

### Idempotency
- **Optional `Idempotency-Key` header on `POST /payments`.** Same key and same request replays the stored response; a different request, or one still in progress, gets `409`. Bank failures and unexpected errors are stored against the key too, so a retry replays them and the merchant must use a new key. Without the header, every request is a new payment. See [ADR 0001](docs/adr/0001-optional-idempotency-key-with-stored-failures.md).
- **Request fingerprint is an HMAC-SHA256 with a random per-process key,** not a plain hash. A plain hash of card number and CVV can be brute-forced.
- **A blank or over-255-character key is `400` Rejected** (field `Idempotency-Key`). The limit exists because keys never expire: it bounds memory and what a client-controlled value can put into logs, and it is comfortably above a UUID (36 characters). Error codes: `idempotency_conflict` and `idempotency_request_in_progress` (both `409`). An unexpected exception becomes `500 internal_error` with a fixed message, and is stored and replayed like any other outcome.
- **Known limits (production would differ):** keys aren't scoped per merchant (there is no authentication; production would use `merchantId + key`) and never expire (in-memory store; production would use a TTL such as 24 h). After a timeout the bank may have authorised, so a retry with a *new* key can duplicate the charge; this needs an idempotency key towards the acquirer or reconciliation.

## Observability
- Every log line carries a request id (`X-Request-Id` from the merchant if it is up to 64 characters of `[A-Za-z0-9-]`, otherwise a generated UUID), which is also returned in the response header.
- One log line per payment outcome (payment id, outcome, bank latency; never card data). Bank unavailable (`502`) is `WARN`; outcome unknown (`504`) and a bank `4xx` are `ERROR`.
- Metrics: counter `payments` tagged `outcome` (`authorized`, `declined`, `rejected`, `bank_unavailable`, `bank_outcome_unknown`; replays are not counted) and timer `bank.call.duration`. Only `health` and `metrics` are exposed. `spring-boot-starter-actuator` is the only new dependency: it provides health and Micrometer.
- Read them: `curl localhost:8090/actuator/health`, `curl localhost:8090/actuator/metrics/payments`, `curl 'localhost:8090/actuator/metrics/payments?tag=outcome:declined'`.

### Alerting (not implemented)
The app only exposes the counters. A monitoring system would scrape them and own the alert rules, for example: a decline rate well above its usual level (relative, with a minimum volume, not a fixed threshold), any `bank_outcome_unknown` at all, and no payment traffic for a while.

## Next steps
Consciously left out:
- Idempotency keys scoped per merchant and with a TTL.
- An idempotency key or reconciliation towards the acquirer.
- Refunds and captures using the stored authorization code.
- A Prometheus registry and alert rules.
- Luhn check.
- An `Idempotent-Replayed: true` response header on replays, for debugging; the status code stays the original one.
- Merchant authentication (e.g. API keys); it is also what makes idempotency keys scopeable per merchant and lets `GET /payments/{id}` return only the caller's own payments.
- A lease on in-progress idempotency reservations: with a shared store, an instance dying mid-request would leave the key in progress forever. The lease must be well above the bank read timeout so it never overrides a request that is still running. Today, with the in-memory store, this can only happen after a JVM `Error`.
- Docker layer caching for dependencies.
- Testcontainers instead of a manually started simulator for the end-to-end test.
- Splitting the HMAC fingerprint and metrics out of `PaymentGatewayService`.
