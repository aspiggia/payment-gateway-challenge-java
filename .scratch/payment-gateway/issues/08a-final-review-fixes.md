# 08a: Final review fixes

**What to build:** Fixes and README additions from the human walk-through of the finished gateway. No change to the API contract (status codes, response bodies, headers) except the extra field names in one log line. Small, mechanical changes; the existing tests are the safety net and must stay green throughout.

**Blocked by:** 08: End-to-end test and run instructions.

**Status:** ready-for-agent

Code:

- [ ] **One constant for the `Idempotency-Key` header**, e.g. `PaymentGatewayController.IDEMPOTENCY_KEY_HEADER`, used by both the `@RequestHeader` in the controller and the field name in `PaymentRequestValidator`'s errors (same style as `RequestIdFilter.HEADER`). Field names such as `"card_number"` stay as literals
- [ ] **One validation call in the service:** `PaymentRequestValidator.validate(request, idempotencyKey)` returns the combined list of field errors (body and header), replacing the two calls plus `ArrayList` copy in `PaymentGatewayService`. Behaviour unchanged: all failing fields are still reported together
- [ ] **Regex instead of the digit loop:** `isDigitsOfLength` is replaced by two precompiled `Pattern` constants, `[0-9]{14,19}` for the card number and `[0-9]{3,4}` for the CVV (`[0-9]`, not `Character.isDigit`, which accepts non-ASCII digits)
- [ ] **Rejected log line names the failing fields:** e.g. `Payment outcome=Rejected errors=[card_number,cvv]` instead of `errors=2`. Field names only, never submitted values. For an unreadable body (no field errors) the line says so, e.g. `errors=[body]` or similar
- [ ] **Bank call duration measured once:** compute the elapsed time once (or use Micrometer's `Timer.Sample`) and use the same value for the `bank.call.duration` timer and for `bank_latency_ms` in the log line. It is still recorded on success and on failure
- [ ] **Bank request mapping is a tested factory:** `PaymentGatewayService.toBankRequest()` moves to `BankPaymentRequest.from(PostPaymentRequest)` (same pattern as `PaymentResponse.from(Payment)`). A unit test, no Spring, checks that expiry month `4` / year `2030` becomes `"04/2030"` and that CVV `"012"` stays `"012"`. Today the `%02d` padding is not covered by any test: putting back the skeleton's `%d/%d` must make this test fail
- [ ] **`IdempotencyStore.Outcome` becomes a sealed interface**, done last: `sealed interface Outcome permits Success, Failure` with `record Success(Payment payment)` and `record Failure(RuntimeException exception)`, replacing the record with two fields of which one is always `null`. The service tells them apart with `instanceof` pattern matching (Java 17, no pattern `switch`). The ticket 05 idempotency tests are not modified and must pass unchanged before and after this change

Tests:

- [ ] **`BankClientTest`:** `sendsBankSnakeCaseFieldsAndKeepsLeadingZeros` is renamed `sendsBankSnakeCaseFields` (the client receives an already formatted request; the padding is now tested by the factory test above). Its five `jsonPath` expectations become one strict JSON comparison with a text block: `content().json("""…""", true)`, so an unexpected extra field in the bank request also fails the test

README:

- [ ] **Idempotency section:** the line about the 255-character limit gets its reason: keys never expire, so the limit bounds memory and what a client-controlled value can put into logs; it is comfortably above a UUID (36 characters)
- [ ] **"Next steps" section**, one line each, added to the existing list:
  - an `Idempotent-Replayed: true` response header on replays, for debugging; the status code stays the original one
  - merchant authentication (e.g. API keys); it is also what makes idempotency keys scopeable per merchant and lets `GET /payments/{id}` return only the caller's own payments
  - a lease on in-progress idempotency reservations: with a shared store, an instance dying mid-request would leave the key in progress forever. The lease must be well above the bank read timeout so it never overrides a request that is still running. Today, with the in-memory store, this can only happen after a JVM `Error`

Done when:

- [ ] `./gradlew test` is green with the simulator stopped; no card data in logs or test output
- [ ] One commit, `refactor: final review fixes (ticket 08a)`, listing the changes in the body
