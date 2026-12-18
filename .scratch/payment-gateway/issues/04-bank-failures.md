# 04: Bank failures

**What to build:** When the acquiring bank fails, the merchant gets a clear gateway error instead of a stack trace or the bank's own status. The gateway makes exactly one call to the bank and never retries (see ADR 0002). No Payment is stored when the bank didn't answer.

**Blocked by:** 01: Authorize or decline a payment, 02: Retrieve a payment (needs the error shape).

**Status:** ready-for-agent

- [ ] Bank `503` (card number ending in `0`) returns `502` with code `bank_unavailable`
- [ ] Bank `400`, an unparseable bank body and any other unexpected bank response also return `502`; the merchant never sees the bank's status code or body
- [ ] A bank timeout (connect or read) returns `504` with a distinct code
- [ ] Each failure has its own exception, each mapped to its status in the one exception handler; nothing is swallowed
- [ ] The bank is called once per request (a test asserts there is no retry)
- [ ] Bank client tests use `MockRestServiceServer` and cover 503, 400, an invalid body and a timeout
- [ ] Error bodies and logs contain no card data
- [ ] README decisions section matches (502/504, no retries); committed locally
