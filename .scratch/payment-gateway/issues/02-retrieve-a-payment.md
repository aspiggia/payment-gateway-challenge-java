# 02: Retrieve a payment

**What to build:** A merchant calls `GET /payments/{id}` and gets the stored Payment back, or a clear `404` if there is no such Payment. This ticket also introduces the single error shape used by every later failure, and replaces the skeleton's catch-all "Page not found" handling.

**Blocked by:** 01: Authorize or decline a payment.

**Status:** ready-for-agent

- [ ] `GET /payments/{id}` (plural path) returns the stored Payment with the same fields as the `POST` response and the masked card; it does not return the `authorization_code`
- [ ] An unknown id and a malformed id both return `404` with code `payment_not_found`. The malformed id is handled by mapping `MethodArgumentTypeMismatchException` (Spring's default would be `400`) in the one exception handler, with its own MockMvc test
- [ ] The GET returns the existing `PaymentResponse` (snake_case, from ticket 01a); no new response class
- [ ] The error body has one shape: `status`, `code`, `message`, `errors` (a list of `field` and `message`). `status` is only set for Rejected, and `errors` is empty here. It matches the README decisions section exactly
- [ ] Unknown payment has its own exception, mapped in the one exception handler; the skeleton's generic exception and "Page not found" message are gone, and the existing controller test no longer asserts them
- [ ] The skeleton test no longer relies on an expiry year that would fail validation later
- [ ] Controller tests (MockMvc) cover the 200 and the 404 and check that no full card number appears in the body
- [ ] `./gradlew test` is green with the simulator stopped; committed locally in a single commit (test-after, not a core-logic ticket)
