# CLAUDE.md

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
- H2 (runtime), with `spring-boot-h2console` enabled
- Test: JUnit 5 (Jupiter) via `spring-boot-starter-*-test` modules, `@SpringBootTest`
- No Lombok, no schema migration tool (Flyway/Liquibase), and no code coverage/quality gate tool configured yet

## Domain Conventions

- Use `BigDecimal` for all monetary calculations — never floating-point types — to avoid precision issues in financial computations. Set explicit scale and rounding mode on every `BigDecimal` operation.
