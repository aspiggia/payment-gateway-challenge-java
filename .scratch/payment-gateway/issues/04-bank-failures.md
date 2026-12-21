# 04: Bank failures

**What to build:** When the acquiring bank fails, the merchant gets a clear gateway error instead of a stack trace or the bank's own status. The gateway makes exactly one call to the bank and never retries (see ADR 0002). No Payment is stored when the bank didn't answer.

**Blocked by:** 01: Authorize or decline a payment, 02: Retrieve a payment (needs the error shape).

**Status:** ready-for-agent

- [ ] Bank `503` (card number ending in `0`) returns `502` with code `bank_unavailable`
- [ ] Bank `400`, an unparseable bank body and any other unexpected bank response also return `502`; the merchant never sees the bank's status code or body
- [ ] I/O failures are classified by what the gateway can be sure of. `RestTemplate` wraps them all in `ResourceAccessException`, so the client looks at the cause:
  - `ConnectException` (connection refused, e.g. simulator not running): the request was never sent, so it is a certain non-charge → `502`
  - any other I/O failure (read timeout, connect timeout, connection reset after sending): the outcome is unknown → `504` with a distinct code. A connect timeout is also reported as `SocketTimeoutException`, and telling it apart by message would be fragile, so it is treated as unknown on purpose
- [ ] The README already states this rule ("Calling the bank" section); keep the code consistent with it and don't duplicate the line
- [ ] Two exceptions, one per outcome the merchant sees, not one per bank status: one for `502` and one for `504`, each mapped in the one exception handler; nothing is swallowed. The bank client is the only place that knows about `RestClientException` and its subclasses
- [ ] The bank is called once per request: a test expects exactly one call (`ExpectedCount.once()`) on a failure and calls `verify()`
- [ ] `BankClientTest` (no Spring context, `MockRestServiceServer`) covers 503, 400, an invalid body, a `200` with a missing `authorized` field, a read timeout (`withException(new SocketTimeoutException())`) → `504`, a connection reset (`withException(new SocketException("Connection reset"))`) → `504`, and a refused connection (`withException(new ConnectException())`) → `502`. `PaymentGatewayControllerTest` only checks what the merchant sees for one `502` and one `504` case, and that no Payment is stored
- [ ] Error bodies and logs contain no card data
- [ ] README decisions section matches (502/504, no retries); committed locally
