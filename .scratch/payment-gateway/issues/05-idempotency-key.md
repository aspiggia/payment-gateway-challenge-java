# 05: Idempotency key

**What to build:** A merchant can send an optional `Idempotency-Key` header on `POST /payments` and safely retry after a timeout or lost response without a second charge through the gateway. Follow ADR 0001. Without the header every request is a new payment. Core logic is built test-first.

**Blocked by:** 03: Reject invalid requests, 04: Bank failures.

**Status:** ready-for-agent

- [ ] Same key and same request, finished: the stored response is replayed (same status code and body) and the bank is not called again
- [ ] Same key and a different request: `409` with code `idempotency_conflict`
- [ ] Same key while the first request is still in progress: `409`
- [ ] The key is reserved atomically (`putIfAbsent`) before the bank is called; a concurrent test shows two simultaneous requests with the same key reach the bank once
- [ ] Bank failures (`502`, `504`) are stored against the key and replayed on retry; a new key makes a new attempt
- [ ] Any unexpected exception after the key is reserved is stored as a failure and replayed as `500`; the key is not left "in progress" forever
- [ ] Requests rejected by validation do not reserve the key
- [ ] The request fingerprint is an HMAC-SHA256 with a random key generated at startup, never persisted or logged, and covers card number, CVV, expiry, currency and amount; no card number or CVV is stored in clear
- [ ] Requests without the header are unaffected
- [ ] Git history shows test-first: a `test:` commit then a `feat:` commit
- [ ] README states the known limits (no per-merchant scope, no expiry, new key after a timeout can duplicate the charge); `./gradlew test` green with the simulator stopped

Implementation notes (keep it small; this is the ticket most likely to grow):

- [ ] **One plain class for the store**, e.g. `IdempotencyStore` in `repository`, on a `ConcurrentHashMap<String, Entry>`. `Entry` is a record holding the fingerprint and the outcome (`null` while in progress). Two methods are enough: `reserve(key, fingerprint)` returns the existing entry or `null` if this call reserved the key (`putIfAbsent`), and `complete(key, outcome)`. No interface, no state machine, no extra service class
- [ ] **Store the outcome, not the HTTP response.** The outcome is either the `Payment` or the exception that ended the request. On replay the service returns the same `Payment` (controller answers `201` with the same `Location` and body) or rethrows the same exception, so the one exception handler produces the same status and body. No HTTP bodies are stored
- [ ] **Order in the service:** validate first (rejected requests never touch the store), then reserve, then call the bank. Everything after a successful reservation is in a `try`/`catch (RuntimeException)` that stores the exception as the outcome and rethrows it, so the key can't stay in progress forever
- [ ] **A catch-all handler for unexpected exceptions** (`Exception` → `500`, code `internal_error`, fixed message, logged at `ERROR` without card data), since none exists yet. Needed so a replayed unexpected failure is a `500` with the standard error shape
- [ ] **Two distinct `409` codes:** `idempotency_conflict` (same key, different request) and `idempotency_request_in_progress` (same key, first request not finished)
- [ ] **Header format:** read with `@RequestHeader(name = "Idempotency-Key", required = false)`. A blank value or one longer than 255 characters is `400` Rejected with an error on the `Idempotency-Key` field
- [ ] **Fingerprint:** HMAC-SHA256 over the validated fields joined with a separator; 32-byte key from `SecureRandom` at startup; `Mac` is not thread-safe, so create one per call. The fingerprint is stored as hex or Base64, never the inputs
- [ ] **Tests:** TDD on `IdempotencyStore` (reserve, reserve again, complete, replay) including a concurrency test where several threads reserve the same key and exactly one gets `null`; API tests for replay (bank called once, `ExpectedCount.once()`), conflict, in progress (key reserved directly in the store), a replayed `502`, and a request without the header that still creates two payments
