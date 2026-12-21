# Working agreement for this task

You are implementing the Checkout.com payment gateway take-home in Java. Work through the tickets in `.scratch/` one at a time, in order. Follow every rule below; the HARD RULES are non-negotiable.

## HARD RULES

1. **No external network.** The only real HTTP target allowed is the local bank simulator (`http://localhost:8080`, started with `docker compose up`), and only from the end-to-end test or a manual smoke check the ticket asks for. No other host, no internet calls from code or tests.
2. **Unit and client tests never need Docker.** `./gradlew test` must pass with the simulator stopped.
3. **Never push.** No `git push`, no `git remote add`, no `gh` commands, no PRs. Git is local only.
4. **Never log or persist card data.** No full card number or CVV in logs, exceptions, error bodies, `toString()`, test names or test output. Use the simulator's documented test numbers or obviously fake ones.
5. **Commit locally after each ticket** (see "Git workflow"). Do not move to the next ticket with uncommitted changes.

## Testing approach

- **JUnit 5, AssertJ, Mockito** (all already in `spring-boot-starter-test`). Mock only what crosses a boundary: the bank client, the clock, the repository. Don't mock records or domain classes you can construct.
- **TDD for the core logic** (no I/O): failing test first, minimal implementation, then refactor. This covers request validation, against the rules in `brief.md`:
  - card number: required, 14–19 characters, digits only
  - expiry month 1–12; month + year in the future, checked with an injected `Clock` (edge: the current month)
  - currency: required, 3 characters, one of the 3 accepted codes in the README
  - amount: required, integer
  - CVV: required, 3–4 characters, digits only, leading zeros preserved
  - mapping of the bank result to `Authorized` / `Declined`
  - idempotency rules (replay, conflict on a different request, conflict while in progress, stored bank failure)
- **Test-after for the adapters:**
  - Bank client: Spring's `MockRestServiceServer` (no new dependency). Cover request body and field names, `expiry_date` as `MM/yyyy`, authorized, declined, 400, 503, timeout.
  - API: `@SpringBootTest` + `MockMvc` (or `@WebMvcTest`). Cover status codes, response body, the masked card, 404 for an unknown id, the error format.
- **Exactly one end-to-end test** against the real simulator, covering the three card endings (odd, even, `0`). It is excluded from `./gradlew test` and runs with a separate task (e.g. `./gradlew e2eTest`) after `docker compose up`; the README says how.
- Test names describe behaviour (`rejectsCardNumberShorterThan14Digits`), one behaviour per test, no logic in tests.

## Git workflow (local only)

- Core-logic tickets: two commits, `test: <behaviour>` (failing test) then `feat: <behaviour>` (implementation). History must show test-first.
- Other tickets: one commit, conventional-commit style (`feat:`, `test:`, `fix:`, `refactor:`, `chore:`, `docs:`), referencing the ticket number.
- Run the relevant tests before every commit; never commit red except the deliberate `test:` commit of a TDD step.

## Token and efficiency rules

- **Run only what you're working on**: one test class or method (`./gradlew test --tests '*RequestValidatorTest' -q`). Run the full suite once at the end of each ticket.
- **Quiet output**: `-q`; on failure show only the failing test and the relevant stack trace lines, never full build logs.
- **Don't re-read files you just wrote or edited**, and don't explore the repo beyond what the current ticket needs.
- **Stay in scope**: no refactors, renames, dependency upgrades or formatting changes outside the current ticket.
- **No speculative code**: no abstractions, interfaces or config "for later". Implement what the ticket and the tests require.
- **Ask instead of guessing** when the brief or the ticket is ambiguous: one short question, then wait.
- **Short reports**: after each ticket, at most 5 lines: what was done, tests added (count), commit hash(es), any open question. No code dumps, no recap of previous tickets.

## Definition of done (per ticket)

- Acceptance criteria met, `./gradlew test` green with the simulator stopped
- No card data in logs or output
- README updated if a new decision or assumption was made
- Committed locally; nothing pushed

## Code style: simple and defensible

I will have to explain every line of this code in an interview. Optimise for clarity, not cleverness. The brief explicitly says: no over-engineering.

- Plain, idiomatic Java 17: records, small final classes, constructor injection. No libraries beyond what the task needs; justify any new dependency in one line before adding it (expected: `spring-boot-starter-actuator`, `spring-boot-starter-validation` if used; nothing else without asking).
- Layers: controller → service → bank client and repository. Validation and status mapping are plain classes with no Spring or I/O. No extra layers, ports/adapters modules or design patterns unless they remove real duplication.
- No stream/lambda chains longer than ~3 steps, no reflection, no reactive code. If a loop is clearer, use a loop.
- Small methods with intention-revealing names; comments only for *why*, never for *what*.
- Explicit error handling: distinct exceptions for invalid input, unknown payment and bank failure, each mapped to its own status code in one exception handler; no swallowed exceptions.
- **Decisions**: every non-obvious decision (status codes, what is stored for a rejected payment, bank 503 handling, timeouts, accepted currencies, idempotency) gets 2–3 lines in the README's "Design decisions and assumptions": the decision, the alternative considered, the reason. When it is hard to reverse, surprising and a real trade-off, it also gets an ADR in `docs/adr/`, linked from that line.
- **Observability, kept minimal**: structured log line per payment outcome (payment id, status, bank latency; never card data), Actuator health, a couple of Micrometer metrics (payments by status, bank call duration).
- **Packaging, kept minimal**: multi-stage `Dockerfile`; the gateway added as a service next to the simulator in `docker-compose.yml`; bank URL and timeouts from properties overridable by environment variables.
