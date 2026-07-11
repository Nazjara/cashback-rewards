# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Spring Boot 4.1.0 application on Java 25, built with Maven. Base package: `com.nazjara.cashbackrewards`.
Implements a simple cashback rewards system for a retail application.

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
- No code coverage/quality gate tool configured yet (no Jacoco/Checkstyle/SonarQube in `pom.xml`)

## Architecture

- Package-by-feature: each feature (e.g. `cashbackconfig`, `merchant`) has its own `api` (REST controllers), `dao` (Spring Data repositories), `dto`, `exception`, `model` (JPA entities), and `service` sub-packages. Cross-cutting beans live under `config` (e.g. `ClockConfig`).
- `Clock` is injected as a Spring bean (`ClockConfig`) rather than calling `Instant.now()`/`Clock.systemUTC()` directly, so time can be controlled in tests.
- Merchant cashback config history is append-only: changes to a config never mutate an existing row — they insert a new `MerchantCashbackConfig` row (new `effectiveFrom`, new `status`) and deactivate the prior one, preserving full audit history.
- Concurrent updates to a merchant's config are serialized via pessimistic locking: `MerchantRepository.findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) locks the parent `Merchant` row before reading/writing its configs, rather than optimistic `@Version` locking.
- Errors are mapped to RFC 7807 `ProblemDetail` responses via a single `@RestControllerAdvice` (`GlobalExceptionHandler`) extending `ResponseEntityExceptionHandler`; each domain exception gets its own `@ExceptionHandler` method with a distinct `title`.

## Domain Conventions

- Use `BigDecimal` for all monetary calculations — never floating-point types — to avoid precision issues in financial computations. Set explicit scale and rounding mode on every `BigDecimal` operation.
