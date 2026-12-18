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
