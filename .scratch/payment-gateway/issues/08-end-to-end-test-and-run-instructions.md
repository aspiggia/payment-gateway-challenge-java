# 08: End-to-end test and run instructions

**What to build:** One end-to-end test proves the real gateway works against the real bank simulator, and the README tells a reviewer how to run everything.

**Blocked by:** 05: Idempotency key, 07: Packaging.

**Status:** ready-for-agent

- [ ] Exactly one end-to-end test against the simulator (`http://localhost:8080`) covering a card ending in an odd digit (`Authorized`), an even digit (`Declined`) and `0` (`502`)
- [ ] It is excluded from `./gradlew test` and runs with a separate task (`./gradlew e2eTest`) after `docker compose up bank_simulator`. Kept simple: the test class has `@Tag("e2e")`; `test` excludes the tag and `e2eTest` is a `Test` task that includes only it, using the normal test source set (no new source set, no new dependency)
- [ ] The test is truly end-to-end: `@SpringBootTest(webEnvironment = RANDOM_PORT)` with the real `RestTemplate` towards the simulator (no `MockRestServiceServer`), calling the gateway over HTTP with `TestRestTemplate`. If the simulator isn't running it fails with a clear message, it is not skipped
- [ ] `./gradlew test` is green with the simulator stopped
- [ ] README is rewritten for the reviewer. The skeleton's "Instructions for candidates" and "Template structure" sections are replaced. Order: a short overview of what the gateway does; requirements (JDK 17, Docker); running it (the existing "Running it" section); testing (`./gradlew test` with the simulator stopped, `./gradlew e2eTest` with it running); the API with one `curl` example per endpoint and the Swagger UI URL (`http://localhost:8090/swagger-ui/index.html`); then the existing design decisions and observability sections, unchanged
- [ ] README ends with a short "Next steps" section, one line each, for what was consciously left out: idempotency keys scoped per merchant and with a TTL; an idempotency key or reconciliation towards the acquirer; refunds and captures using the stored authorization code; a Prometheus registry and alert rules; Luhn check; Docker layer caching for dependencies; Testcontainers instead of a manually started simulator for the end-to-end test; splitting the HMAC fingerprint and metrics out of `PaymentGatewayService`
- [ ] No full card number or CVV in any test output
- [ ] Committed locally; nothing pushed
