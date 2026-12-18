# 03: Reject invalid requests

**What to build:** When the merchant's request is invalid, the gateway refuses it with `400` and the outcome `Rejected`, without calling the bank and without creating a Payment. The response lists what was wrong, field by field, and never echoes the submitted values. Validation is a plain class with no Spring or I/O, built test-first.

**Blocked by:** 01: Authorize or decline a payment, 02: Retrieve a payment (needs the error shape).

**Status:** ready-for-agent

Rules (from `brief.md` and the README decisions):

- [ ] Card number: required, 14-19 characters, digits only
- [ ] Expiry month: required, 1-12
- [ ] Expiry month + year must be in the future, checked with an injected `Clock`; the current month is the edge case to test
- [ ] Currency: required, exactly one of `GBP`, `EUR`, `USD`; case-sensitive (`gbp` is rejected)
- [ ] Amount: required, an integer, ≥ 1, fits in an `int`
- [ ] CVV: required, 3-4 characters, digits only, leading zeros preserved

Behaviour:

- [ ] Invalid input returns `400` with `status: "Rejected"`, code `rejected` (or similar, documented in the README) and one entry per failing field in `errors`
- [ ] The bank is not called and nothing is stored (verified in a test)
- [ ] A body that isn't valid JSON, or a wrong-typed field (`"amount": 10.5`, `"amount": "abc"`), returns the same `400` shape
- [ ] No Luhn check
- [ ] No error message, log line or exception contains the card number or CVV
- [ ] Git history shows test-first: a `test:` commit (failing) then a `feat:` commit
- [ ] `./gradlew test` is green with the simulator stopped
