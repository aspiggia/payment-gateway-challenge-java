# 08: End-to-end test and run instructions

**What to build:** One end-to-end test proves the real gateway works against the real bank simulator, and the README tells a reviewer how to run everything.

**Blocked by:** 05: Idempotency key, 07: Packaging.

**Status:** ready-for-agent

- [ ] Exactly one end-to-end test against the simulator (`http://localhost:8080`) covering a card ending in an odd digit (`Authorized`), an even digit (`Declined`) and `0` (`502`)
- [ ] It is excluded from `./gradlew test` and runs with a separate task (`./gradlew e2eTest`) after `docker compose up`
- [ ] `./gradlew test` is green with the simulator stopped
- [ ] README explains how to start the simulator, run the unit tests, run the end-to-end test and open the API docs
- [ ] No full card number or CVV in any test output
- [ ] Committed locally; nothing pushed
