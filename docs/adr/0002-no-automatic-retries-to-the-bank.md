# No automatic retries when calling the acquiring bank

The bank API has no idempotency key and no status endpoint. After a timeout we can't know whether the bank authorised the payment, so an automatic retry could charge the card twice. The gateway makes exactly one call per payment and fails fast: a timeout becomes `504`, any other bank failure becomes `502`, and the merchant decides whether to retry.

## Considered options

- **Retry on `503` / timeout with backoff**: rejected. It is safe only if the bank deduplicates, and this one doesn't. A `503` from the simulator is also deterministic (card ending in `0`), so retrying would never help.

## Consequences

- Merchants see more transient errors than with retries. The optional `Idempotency-Key` (ADR 0001) makes their own retries safe against double charges *through the gateway*.
- In production this needs an idempotency key towards the acquirer, or reconciliation of unknown outcomes, before retries could be enabled.
