# 07: Packaging

**What to build:** Anyone with Docker can start the whole system, gateway and bank simulator, with one command.

**Blocked by:** 01: Authorize or decline a payment (needs the bank URL and timeouts as properties).

**Status:** ready-for-agent

- [ ] A multi-stage `Dockerfile` builds the gateway (build stage with the JDK, run stage with a JRE)
- [ ] `docker-compose.yml` runs the gateway next to the simulator; the gateway reaches the bank by service name, not `localhost`
- [ ] Bank URL and timeouts are set by environment variables in compose
- [ ] The obsolete `version` key in `docker-compose.yml` is removed; `imposters/` and `.editorconfig` are not touched
- [ ] `docker compose up` starts both; a manual smoke check shows a payment ending in an odd digit is `Authorized` through the gateway
- [ ] README says how to start the system
- [ ] `./gradlew test` is still green; committed locally
