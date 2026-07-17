# Cashback Rewards

A cashback rewards service for a retail application, built with **Spring Boot 4.1.0** on **Java 25**.

Customers earn cashback on purchases with partner merchants, bounded by configurable
per-merchant per-transaction and monthly caps, credited to a per-customer/per-merchant
rewards balance — and clawed back proportionally when a purchase is refunded, so the
balance always reflects net completed spend.

## Features

- **Merchant cashback configuration** — per-merchant rate + per-transaction/monthly caps,
  with append-only, effective-dated history (no retroactive changes, full audit trail).
- **Cashback earning** — idempotent per purchase, capped by `min(rate × amount, per-transaction cap, monthly headroom)`,
  concurrency-safe under a pessimistic lock on the customer/merchant balance.
- **Refund reversal** — claws back cashback proportionally on partial refunds and exactly
  on the closing refund, with dedicated handling for no-earning refunds and over-refunds,
  and restores monthly-cap headroom.

See [`CLAUDE.md`](CLAUDE.md) for the full architecture and domain conventions.

## Built with an agentic workflow

This project was designed and implemented end-to-end using [Claude Code](https://claude.com/claude-code),
as a way to explore agentic software development in practice — not just code generation, but the
surrounding scaffolding that makes it reliable on a real, multi-feature codebase:

- **[`FEATURE.md`](FEATURE.md)** is the main design artifact: a full feature elaboration —
  goals, user stories, acceptance criteria, business rules, and Product Owner/Developer/QA
  perspectives for each — produced by a custom design skill dedicated to turning a rough
  feature idea into a review-ready, implementation-grade spec before any code was written.
- **Skills** then carried each user story from spec to shipped code: turning a story into a
  step-by-step plan, executing that plan with review checkpoints, and a final code review pass
  — each a distinct, reusable skill rather than one monolithic prompt.
- **A path-scoped rule** encodes this project's Java/Spring conventions (Lombok usage,
  constructor injection, test structure, Javadoc scope) and is pulled in automatically whenever
  relevant files are touched, keeping generated code consistent without repeating instructions.
- **Hooks** enforce and automate parts of the workflow outside the model itself (e.g. rewriting
  shell commands to token-efficient equivalents), and **MCP servers** (context7, GitHub, Maven, etc.) give
  the agent structured access to project and ecosystem operations instead of raw shell parsing.

The result is a codebase where `CLAUDE.md` and `FEATURE.md` are living project artifacts, not just
comments — kept in sync with the code as it evolved, the same way a human team would maintain
design docs and contributing guides.

## Stack

Spring Web MVC · Spring Data JPA · Spring Validation · Lombok · H2 · JUnit 5 + Mockito · Jacoco

## Running it

```bash
./mvnw spring-boot:run   # run the app
./mvnw clean install     # build + test
./mvnw test               # tests only, with a Jacoco report at target/site/jacoco/index.html
```
