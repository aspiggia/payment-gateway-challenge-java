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

## Proposed, to confirm

### Status code when the bank fails
- Bank returns `503` or an unexpected error → `502 Bad Gateway`.
- Bank call times out → `504 Gateway Timeout`.

## Still open
- Response body for errors (rejected, conflict, bank failure): format and fields.
- Bank timeouts (connect/read) and how they're configured.
