# 01a: Ticket 01 review fixes

**What to build:** Fixes from the human review of ticket 01, done before ticket 02 so that the GET and every later ticket build on them. One API response class for POST and GET, one JSON naming convention across the whole API, and a separate test for the bank client's contract with the simulator. No behaviour change for the merchant other than the JSON field names.

**Blocked by:** 01: Authorize or decline a payment.

**Status:** ready-for-agent

- [ ] `PostPaymentResponse` is renamed `PaymentResponse` and is the response of both `POST /payments` and `GET /payments/{id}` (the brief's two response tables are identical). The commit message says so explicitly, e.g. `refactor: merge identical Get/PostPaymentResponse into PaymentResponse (the brief's tables are identical; see docs/skeleton-review.md)`, and explains that `GetPaymentResponse` was deleted in ticket 01 for this reason
- [ ] Every JSON field of the API is snake_case, in requests, responses and error bodies (`card_number_last_four`, `expiry_month`, …), set once with `spring.jackson.property-naming-strategy=SNAKE_CASE` in `application.properties`. Existing `@JsonProperty` annotations may stay. Tests asserting camelCase names (e.g. `$.cardNumberLastFour`) are updated, and the README decisions section gets one line for it
- [ ] A new `BankClientTest` tests the bank client on its own: no Spring context, `MockRestServiceServer` bound to the `RestTemplate`
- [ ] `sendsBankTheSimulatorFieldNamesAndZeroPaddedExpiryDate` moves from `PaymentGatewayControllerTest` to `BankClientTest`, renamed `sendsBankSnakeCaseFieldsWithZeroPaddedExpiryAndCvv`, calling the bank client directly. Assertions are unchanged: URL, snake_case field names, `expiry_date` as `04/2030`, CVV `"012"`, `bank.verify()`
- [ ] `PaymentGatewayControllerTest` no longer asserts the format of the request sent to the bank; it only checks what the merchant sees (status code, `Location`, response body, no card data). It keeps using `MockRestServiceServer`, not a mock of the bank client
- [ ] `./gradlew test` is green with the simulator stopped; committed locally

**Not in this ticket:** a malformed id on `GET /payments/{id}` returning `404 payment_not_found` instead of Spring's default `400` (from `MethodArgumentTypeMismatchException`). It is already an acceptance criterion of ticket 02; implement it there, with a test.
