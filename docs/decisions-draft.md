# Design decisions (draft)

Input for the requirements session. Once confirmed, these move into the README section "Design decisions and assumptions".

## Settled

### Framework and skeleton
- Stay on Spring Boot 3.1.5 and `RestTemplate`, as provided. Minimal changes to the skeleton; `RestClient` would need Boot 3.2+.

### Storage
- In-memory repository, as the brief allows. `ConcurrentHashMap` instead of `HashMap` (the bean is a singleton hit by concurrent requests). It stores a domain object, not the API response DTO.
- Only the last four digits of the card number are stored. CVV and full card number are never stored or logged.

### Accepted currencies
- `GBP`, `EUR`, `USD`. The brief asks for no more than 3.

### Rejected payments
- Invalid input → `400 Bad Request`; the bank is not called.
- No payment is created and nothing is stored, so there is no id to retrieve. The brief defines Rejected as "no payment could be created".

### Calls to the bank
- No automatic retries. The bank API has no idempotency key and no status endpoint, so after a timeout the outcome is unknown and a retry could charge the card twice. In production this needs an idempotency key towards the acquirer or reconciliation.

### Idempotency (merchant → gateway)
- Optional `Idempotency-Key` header on `POST /payments`. The merchant decides whether to use it; without it, every request is a new payment. Same convention as Checkout (`Cko-Idempotency-Key`) and Stripe.
- Can't be derived from the payload: two identical payments can both be legitimate.
- The key is reserved with `putIfAbsent` before the bank is called, so two concurrent requests with the same key can't both reach the bank.
- Stored per key: a fingerprint of the request (hash, no card number or CVV in clear) and the response given.
- Same key, same request, finished → the stored response is replayed and the bank is not called.
- Same key, different request → `409 Conflict`.
- Same key, first request still in progress → `409 Conflict`.
- Bank failure is stored too: a retry with the same key replays the same error, and the merchant must use a new key to try again. Risk to document: after a timeout the bank may have authorised, so a retry with a new key could duplicate the charge.
- Keys are not scoped per merchant because there is no authentication; in production the scope is `merchantId + key`. Keys never expire (in-memory store); in production they'd have a TTL (e.g. 24 h).
- Requests rejected by validation don't reserve a key.

### Status code when the bank fails
- Any non-timeout bank failure → `502 Bad Gateway`: bank `503`, bank `400` (it means a gateway bug, since the gateway already validated), unparseable or unexpected bank response. The merchant never sees the bank's own status.
- Bank call times out → `504 Gateway Timeout`.

### Error body
- One shape for all errors: `{ "status", "code", "message", "errors": [{ "field", "message" }] }`. Extends the skeleton's `ErrorResponse`; no RFC 7807 `ProblemDetail`.
- Validation failure → `400`, `status: "Rejected"`, per-field `errors`. Other errors (409, 404, 502, 504, 500) carry a `code` (e.g. `idempotency_conflict`, `payment_not_found`, `bank_unavailable`) and no `status`.
- Messages never contain submitted values (no card number or CVV).

### Bank timeouts
- Connect 2 s, read 5 s, as `bank.connect-timeout` and `bank.read-timeout` properties, overridable by environment variables. A timeout maps to `504`, with no retry.

### Request fingerprint (idempotency)
- HMAC-SHA256 with a random key generated at startup, never persisted or logged. A plain hash of card number + CVV can be brute-forced (3-digit CVV, structured card numbers).
- Covers card number, CVV, expiry, currency and amount.

### Unexpected failure after a key is reserved
- Any unexpected exception after `putIfAbsent` is stored as a failure against the key (a `500` replayed on retry). Releasing the key would allow a double charge if the bank had already authorised.

### Extra validation rules
- Amount ≥ 1 and fits in an `int`. Currency is case-sensitive (`gbp` rejected).
- Invalid JSON or a wrong-typed field (`"amount": 10.5`, `"amount": "abc"`) → `400` Rejected, same error shape.
- No Luhn check: not in the brief, and it would reject the simulator's own test cards.

### Retrieving a payment
- `GET /payments/{id}`; unknown and malformed ids both → `404 payment_not_found`.

### Payment status vs Rejected
- `PaymentStatus` has only `Authorized` and `Declined`. `Rejected` is a request outcome (no Payment, no id), not a stored status. See `GLOSSARY.md`.
