# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Spring Boot 4.1.0 application on Java 25, built with Maven. Base package: `com.nazjara.cashbackrewards`.
Implements a cashback rewards system for a retail application: customers earn cashback on purchases
with partner merchants, bounded by per-merchant per-transaction and monthly caps, credited to a
per-customer/per-merchant rewards balance, and clawed back proportionally when a purchase is refunded.

## Commands

- Build: `./mvnw clean install`
- Run: `./mvnw spring-boot:run`
- Run all tests: `./mvnw test`
- Run a single test class: `./mvnw test -Dtest=CashbackRewardsApplicationTests`
- Run a single test method: `./mvnw test -Dtest=CashbackRewardsApplicationTests#contextLoads`

## Stack

- Spring Web MVC, Spring Data JPA, Spring Validation
- Lombok (annotation processor configured in `maven-compiler-plugin`)
- H2 (runtime), with `spring-boot-h2console` enabled; schema is `create-drop` (no Flyway/Liquibase)
- Test: JUnit 5 (Jupiter) + Mockito via `spring-boot-starter-*-test` modules, `@SpringBootTest`
- Jacoco (`jacoco-maven-plugin`) generates a coverage report on every `./mvnw test`, at `target/site/jacoco/index.html`; no coverage threshold is enforced (report-only, no `jacoco:check`). No Checkstyle/SonarQube configured.

## Architecture

- Package-by-feature: each feature (e.g. `cashbackconfig`, `merchant`, `earning`) has its own `api` (REST controllers), `dao` (Spring Data repositories), `dto`, `exception`, `model` (JPA entities), and `service`/`calculator` sub-packages. Cross-cutting beans live under `config` (e.g. `ClockConfig`).
- `Clock` is injected as a Spring bean (`ClockConfig`) rather than calling `Instant.now()`/`Clock.systemUTC()` directly, so time can be controlled in tests.
- Merchant cashback config history is append-only: changes to a config never mutate an existing row — they insert a new `MerchantCashbackConfig` row (new `effectiveFrom`, new `status`) and deactivate the prior one, preserving full audit history.
- Concurrent updates to a merchant's config are serialized via pessimistic locking: `MerchantRepository.findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) locks the parent `Merchant` row before reading/writing its configs, rather than optimistic `@Version` locking.
- Cashback earning (`earning` package, `CashbackEarningService.earn`) records a purchase and credits cashback:
  - **Idempotency**: `CashbackEntry` has a unique constraint on `purchase_id`; a repeat request with the same `purchaseId` returns the existing entry instead of double-crediting.
  - **Caps**: `CashbackCalculator` (a stateless `@UtilityClass`) computes `min(purchaseAmount * rate, perTransactionCap, monthlyHeadroom)`; monthly headroom is `monthlyCap − CashbackEntryRepository.sumCreditedAmount(...)`, summed over a half-open calendar-month window in UTC (resets on the 1st).
  - **Concurrency**: `RewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) locks the customer/merchant balance row before computing and crediting, serializing concurrent earns for the same pair so the monthly cap can't be exceeded under a race.
  - Max purchase amount is configurable via `CashbackEarningProperties` (`cashback.earning.max-purchase-amount`, `@ConfigurationProperties`).
- Cashback reversal (`refund` package, `CashbackReversalService.reverse`, exposed via `POST /api/refunds`) claws back cashback for a purchase refund:
  - **Idempotency**: `RefundReversal` has a unique constraint on `refund_event_id`; a repeat request with the same `refundEventId` returns the existing reversal. A no-earning refund (no `CashbackEntry` for the `purchaseId`) is saved as a zero-clawback `NO_EARNING` reversal via a separate `REQUIRES_NEW` transaction with a `DataIntegrityViolationException` fallback, so it survives even if the enclosing `@Transactional reverse` call rolls back.
  - **Calculation**: `RefundClawbackCalculator` (stateless `@UtilityClass`) claws back proportionally to the refunded fraction of the purchase (`creditedAmount * refundAmount / purchaseAmount`) for a partial refund, or the full remaining credited amount for a refund that closes out or exceeds the purchase (status `APPLIED`, or `OVER_REFUND` if cumulative refunds exceed the purchase amount); `RefundReversalRepository.sumRefundAmount`/`sumClawbackAmount` track running totals per `purchaseId`.
  - **Ownership check**: a `CashbackEntry` owned by a different customer/merchant than the request throws `RefundOwnershipMismatchException` (mapped to a 404, since there's no matching entry for that customer/merchant).
  - **Concurrency**: reuses `RewardsBalanceRepository.findByCustomerIdAndMerchantIdForUpdate` to lock the same balance row before debiting it (`RewardsBalance.debit`), re-checking `findByRefundEventId` after acquiring the lock to catch a concurrent duplicate.
  - Reversals feed back into the earning monthly cap: `CashbackEarningService.earn` adds `RefundReversalRepository.sumReversedAmountForMonth` (clawbacks attributed to the *earning's* month via `CashbackEntry.earnedAt`) back into `monthlyHeadroom`, so a clawback frees up cap room for new earnings.
- Errors are mapped to RFC 7807 `ProblemDetail` responses via a single, feature-agnostic `@RestControllerAdvice` (`GlobalExceptionHandler`, in `cashbackconfig.exception`) extending `ResponseEntityExceptionHandler`; it handles exceptions from every feature (not just `cashbackconfig`), and each domain exception gets its own `@ExceptionHandler` method with a distinct `title`.

## Domain Conventions

- Use `BigDecimal` for all monetary calculations — never floating-point types — to avoid precision issues in financial computations. Money is scaled to 2 decimal places with `RoundingMode.HALF_UP` on every `BigDecimal` operation.
