# Checkout.com payment gateway (take-home)

Spring Boot 3.1 / Java 17 REST API that lets a merchant process a card payment through an acquiring bank (simulated) and retrieve a previous payment. Take-home exercise, 3–5 hours of work: keep it small.

## Read before working
- `brief.md`: the original brief. This is the spec for behaviour and validation rules.
- `docs/agents/working-agreement.md`: **how to implement each ticket** (hard rules, testing approach, git workflow, efficiency rules, code style, definition of done). Follow it for every ticket.
- `docs/skeleton-review.md`: known defects of the starter skeleton and of the bank simulator.
- `README.md`, section "Design decisions and assumptions": the settled decisions. Don't re-decide what's settled there; flag any conflict instead.
- `docs/decisions-draft.md`: decisions taken so far. "Settled" is not to be re-discussed; "Proposed" and "Still open" are.

## What is assessed
Observability, packaging/hosting, technical documentation, API design, code design, testing mindset. Each needs a small, visible answer; none needs a big one.

## Domain vocabulary
Use these terms in code, tests, API and docs.
- **Payment**: a merchant's request to charge a card, and its stored result.
- **Merchant**: the API client of the gateway.
- **Acquiring bank** (`Bank` in code): the downstream that authorises the payment; here the Mountebank simulator.
- **Payment status**: `Authorized` or `Declined` (bank answered), `Rejected` (the gateway refused invalid input without calling the bank).
- **Masked card**: only the last four digits of the card number ever leave the gateway.

## Rules
- **Keep the skeleton's choices unless the ticket says otherwise**: Spring Boot 3.1.5, `RestTemplate`, the in-memory repository. No framework upgrades.
- **Don't change** `imposters/` or `.editorconfig`.
- Amounts are integer minor units (`long` or `int` as decided in the README); never `double`/`float`/`BigDecimal`.
- **Card data is never logged, stored or echoed in full**: no full card number or CVV in logs, exceptions, error responses, `toString()`, test output or the repository. Only the last four digits are kept.
- **Never push.** No `git push`, no `git remote add`, no `gh` commands, no PRs (the brief forbids PRs against cko-recruitment repos). Git is local only.
- **Commit locally after each ticket.** Never start the next ticket with uncommitted changes. Outside ticket work, commit only when asked.

## Agent skills

### Issue tracker
Issues and specs live as local markdown files under `.scratch/<feature>/`, one file per ticket, numbered in the order they must be done (`01-…md`). Each file has a title, a `Status:` line, the behaviour to implement and its acceptance criteria.

### Triage labels
Recorded as the `Status:` line of each issue file: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`.

### Domain docs
Single context. The vocabulary is the "Domain vocabulary" section above; decisions live in the README. No separate glossary or ADR folder.
