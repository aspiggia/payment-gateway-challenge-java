# 08b: An unreadable bank answer is an unknown outcome

**What to build:** Today a bank `200` whose body can't be read, or that has no `authorized` field, becomes `BankUnavailableException` → `502`, which tells the merchant "the payment certainly did not happen, retry with a new key". That is wrong: the bank processed the request and answered `200`; we just can't tell whether it authorised. It is the same situation as a timeout, so it must be `BankOutcomeUnknownException` → `504`, logged at `ERROR`. Otherwise a retry with a new key could charge the card twice.

The rule becomes: a payment is a certain non-charge only when the request never reached the bank (refused connection) or the bank answered with an error status (4xx, 5xx). Whenever the request may have reached the bank and there is no usable answer, the outcome is unknown.

**Blocked by:** 08a: Final review fixes.

**Status:** ready-for-agent

- [ ] In `BankClient.authorize`, the `catch (RestClientException ex)` branch (reached only for a 2xx with an unreadable body, since error statuses are caught by `RestClientResponseException` above it) throws `BankOutcomeUnknownException` instead of `BankUnavailableException`. Its comment is corrected: the bank answered `200`, so it may have charged the card
- [ ] The `response == null || response.authorized() == null` check also throws `BankOutcomeUnknownException`
- [ ] `classifyIoFailure` is unchanged
- [ ] `BankClientTest`: `unparseableBankBodyIsBankUnavailable` and `bankResponseWithoutAuthorizedFieldIsBankUnavailable` are renamed (`…IsOutcomeUnknown`) and now expect `BankOutcomeUnknownException`. Any API or observability test that expects `502` for these two cases now expects `504` with code `bank_outcome_unknown`
- [ ] README, "Calling the bank": the rule line becomes "Only a refused connection or a bank error status is a certain non-charge; whenever the request may have reached the bank and there is no usable answer (timeout, connection reset, unreadable `200`), the outcome is unknown", and the `502`/`504` line is aligned with it
- [ ] No other change; `./gradlew test` is green with the simulator stopped; one commit, `fix: treat an unreadable bank answer as an unknown outcome (ticket 08b)`
