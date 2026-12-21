# 01: Authorize or decline a payment

**What to build:** A merchant sends `POST /payments` with a valid request. The gateway calls the acquiring bank once and returns the Payment as `Authorized` or `Declined`, with a generated id and the masked card. The Payment is stored. This is the tracer bullet through controller, service, bank client and repository. Fix the skeleton defects in `docs/skeleton-review.md` for every class this ticket touches, and mention each fix in the commit message.

**Blocked by:** None (can start immediately).

**Status:** ready-for-agent

- [ ] A valid request whose card number ends in an odd digit returns `Authorized`; one ending in an even digit returns `Declined` (the bank is mocked with `MockRestServiceServer`; no Docker needed)
- [ ] The response has exactly: id, status, last four card digits, expiry month, expiry year, currency, amount. It never contains the full card number, the CVV or the `authorization_code`
- [ ] The bank request uses the simulator's field names and `expiry_date` as `MM/yyyy` (e.g. `04/2025`, with the leading zero)
- [ ] CVV and last four digits are strings, so leading zeros are preserved; missing fields are no longer deserialised as `0`
- [ ] The stored Payment is a domain object, not the API response. It holds id, status, last four digits, expiry month, expiry year, currency, amount and the bank's `authorization_code` (empty for declined). The full card number and CVV are never stored
- [ ] The repository is thread-safe (`ConcurrentHashMap`)
- [ ] Bank URL, connect timeout (2 s) and read timeout (5 s) come from properties and can be overridden by environment variables
- [ ] `toString()` of every request and response class contains no card data; the `PostPaymentResponse` / `GetPaymentResponse` duplication is resolved
- [ ] Amounts are integers in minor units
- [ ] `./gradlew test` is green with the simulator stopped; no card data in logs or test output
- [ ] README decisions section updated if a new decision was made; committed locally
