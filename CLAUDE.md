# Checkout.com payment gateway (take-home)

Spring Boot 3.1 / Java 17 REST API that lets a merchant process a card payment through an acquiring bank (simulated) and retrieve a previous payment. Take-home exercise, 3–5 hours of work: keep it small.

## Read before working
- `brief.md`: the original brief. This is the spec for behaviour and validation rules.
- `docs/agents/working-agreement.md`: **how to implement each ticket** (hard rules, testing approach, git workflow, efficiency rules, code style, definition of done). Follow it for every ticket.
- `GLOSSARY.md`: domain vocabulary. Use these terms in code, tests, API and docs.
- `docs/adr/`: rationale for the decisions with a real trade-off.
- `README.md`, section "Design decisions and assumptions": the short summary of every settled decision, linking to its ADR when there is one. Don't re-decide what's settled; flag any conflict instead.
- `docs/skeleton-review.md`: known defects of the starter skeleton and of the bank simulator.

## What is assessed
Observability, packaging/hosting, technical documentation, API design, code design, testing mindset. Each needs a small, visible answer; none needs a big one.

## Rules
- **Keep the skeleton's choices unless the ticket says otherwise**: Spring Boot 3.1.5, `RestTemplate`, the in-memory repository. No framework upgrades.
- **Don't change** `imposters/` or `.editorconfig`.
- **Keep the skeleton's package layout** (`controller`, `service`, `repository`, `model`, `enums`, `exception`, `configuration`) and evolve the existing classes in place; create a new class only when no existing one fits.
- **Fix the defects in `docs/skeleton-review.md` in the ticket that touches that class**, not in a separate clean-up ticket, and mention the fix in the commit message.
- Amounts are integer minor units; never `double`/`float`/`BigDecimal`.
- **Card data is never logged, stored or echoed in full**: no full card number or CVV in logs, exceptions, error responses, `toString()`, test output or the repository. Only the last four digits are kept.
- **Never push.** No `git push`, no `git remote add`, no `gh` commands, no PRs (the brief forbids PRs against cko-recruitment repos). Git is local only.
- **Commit locally after each ticket.** Never start the next ticket with uncommitted changes. Outside ticket work, commit only when asked.

## Agent skills

### Issue tracker
Issues and specs live as local markdown files under `.scratch/<feature>/`, one file per ticket, numbered in the order they must be done (`01-…md`). Each file has a title, a `Status:` line, the behaviour to implement and its acceptance criteria.

### Triage labels
Recorded as the `Status:` line of each issue file: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`.

### Domain docs
Single context: one `GLOSSARY.md` at the repo root and ADRs in `docs/adr/`. Write an ADR only when a decision is hard to reverse, surprising without context and a real trade-off (expected: two or three in total, e.g. idempotency, no retries towards the bank). Everything else is a line in the README.
