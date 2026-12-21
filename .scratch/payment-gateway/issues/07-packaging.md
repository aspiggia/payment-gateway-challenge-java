# 07: Packaging

**What to build:** Anyone with Docker can start the whole system, gateway and bank simulator, with one command.

**Blocked by:** 01: Authorize or decline a payment (needs the bank URL and timeouts as properties).

**Status:** ready-for-agent

- [ ] A multi-stage `Dockerfile` builds the gateway: build stage on `eclipse-temurin:17-jdk` running `./gradlew bootJar` (tests are not run in the image build; they run with `./gradlew test`), run stage on `eclipse-temurin:17-jre` with only the jar, running as a non-root user, exposing `8090`
- [ ] A `.dockerignore` keeps local build output and IDE files out of the build context (`build/`, `.gradle/`, `.idea/`, `.git/`)
- [ ] `docker-compose.yml` has a `gateway` service next to `bank_simulator`: built from the `Dockerfile`, port `8090:8090`, `depends_on: bank_simulator`. It reaches the bank by service name (`http://bank_simulator:8080`), not `localhost`
- [ ] Bank URL is set by an environment variable in compose using Spring's relaxed binding (`BANK_URL` → `bank.url`); `application.properties` keeps `http://localhost:8080` as the default for running the gateway outside Docker. No other config change
- [ ] The obsolete `version` key in `docker-compose.yml` is removed; `imposters/` and `.editorconfig` are not touched
- [ ] `docker compose up` starts both; a manual smoke check shows a payment ending in an odd digit is `Authorized` through the gateway
- [ ] README documents both ways to run it: everything in Docker (`docker compose up`), or the simulator only (`docker compose up bank_simulator`) with the gateway from `./gradlew bootRun`; and that the two can't run at the same time because both use port `8090`. Plus one `curl` smoke check
- [ ] `./gradlew test` is still green; committed locally
