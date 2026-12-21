# Optional `Idempotency-Key` on `POST /payments`, with failures stored against the key

A merchant that times out or loses a response must be able to retry without charging the card twice. We chose an optional `Idempotency-Key` header, the convention used by Checkout (`Cko-Idempotency-Key`) and Stripe. Without the header every request is a new payment, because two identical payloads can both be legitimate and so the payload can't identify a retry.

The key is reserved with `putIfAbsent` before the bank is called, so two concurrent requests with the same key can't both reach the bank. The store keeps a fingerprint of the request and the response given. The fingerprint is an HMAC-SHA256 with a random per-process key, because a plain hash of card number and CVV can be brute-forced.

- Same key, same request, finished: the stored response is replayed and the bank is not called.
- Same key, different request, or first request still in progress: `409 Conflict`.
- Requests rejected by validation don't reserve a key.
- Bank failures and any unexpected exception after reservation are stored too, and replayed on retry. The merchant must use a new key to try again.

## Considered options

- **Derive the key from the payload**: rejected, two identical payments can both be legitimate.
- **Release the key on failure so the same key can be retried**: rejected, after a timeout the bank may already have authorised, so the retry could charge the card twice. Storing the failure is the safe default.

## Consequences

- A retry with a *new* key after a timeout can still duplicate the charge. Closing that gap needs an idempotency key towards the acquirer or reconciliation (see ADR 0002).
- Keys are not scoped per merchant (no authentication) and never expire (in-memory store). In production the scope would be `merchantId + key` with a TTL, e.g. 24 h.
