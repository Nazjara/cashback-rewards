# Feature: Basic Cashback Calculations

**Status:** Ready
**Stage:** Finalized — all 3 stories spec-quality, fully settled & `java.md`-grounded (PO+Dev+QA);
US2 ripples applied; Gate B approved. Each story feeds `writing-plans` as its spec.
**Open questions:** 0 (0 blocking)
**Last updated:** 2026-07-07

> **[READY]:** Gate B approved; the feature is finalized. All three stories are fully elaborated,
> settled, and java.md-grounded; **0 open questions**. To implement a story, run **writing-plans**
> against it (e.g. `Use writing-plans on US1 in FEATURE.md`) — it reads the story as its spec and
> inherits the Assumptions & constraints section; subtask breakdown and sizing happen there, not
> here. Then executing-plans / subagent-driven-development turns each plan into code.

## Overview
Customers earn cashback on purchases with partner merchants. Cashback is a
per-merchant percentage of the purchase amount, bounded by two per-merchant earning
caps (a per-transaction cap and a monthly cap), and credited to the customer's
rewards balance. When a purchase is refunded (fully or partially), the corresponding
cashback is clawed back so the ledger reflects net completed spend.

## Goals & success metrics
- Customers earn accurate cashback per merchant configuration, credited automatically on purchase.
- Business cashback liability is bounded per merchant via configurable per-transaction and monthly caps.
- Refunds correctly reverse cashback; a fully refunded purchase nets to zero cashback with no rounding residue.
- **Success metric:** the rewards ledger reconciles to net completed spend (earned − reversed) with zero drift.

## Out of scope
- Cashback expiry / lapsing.
- Per-customer earning caps (only per-merchant caps are in scope).
- Multi-currency handling (decided single-currency — FEAT-Q4).
- Redemption / spending of the rewards balance (this feature only earns and reverses).
- Chargebacks, cancellations, and price-adjustment credits as distinct reversal types (US3-PO-Q9: purchase refunds only).
- Scheduled / future-dated config changes (FEAT-Q5: immediate-on-save only).
- Merchant catalogue management (US1 assumes a merchant identifier already exists).

## Assumptions & constraints
- **Stack baseline:** Spring Boot 4.1.0 on Java 25, built with Maven. Spring Web MVC,
  Spring Data JPA, Spring Validation. H2 at runtime. Tests: JUnit 5 (Jupiter),
  `@SpringBootTest`. No schema-migration tool, no coverage gate. Base package
  `com.nazjara.cashbackrewards`. (From project `CLAUDE.md` + `pom.xml`.)
- **Stack conventions (FEAT-Q8, resolved):** `~/.claude/rules/java.md` governs — Lombok
  (`@RequiredArgsConstructor`, `@Slf4j`, `@Builder`), Java `record` DTOs, constructor
  injection, `@ExtendWith(MockitoExtension.class)` tests — overriding CLAUDE.md's "No Lombok."
  US1/US2 Dev/QA lanes have been re-grounded accordingly; all Dev/QA lanes are now java.md-grounded.
- **Monetary convention:** all money math uses `BigDecimal`, scale **2 dp**, rounding
  **HALF_UP** (FEAT-Q6) — never floating point.
- **Cap model (decided):** each merchant has TWO caps, both a maximum cashback *amount*
  (FEAT-Q1): a **per-transaction cap** and a **monthly cap**, tracked **per customer,
  per merchant** (FEAT-Q3). Monthly window = **calendar month, resets 00:00 UTC on the
  1st** (FEAT-Q7).

## Feature-level questions

### Open
_None._

### Resolved
> **Decision (FEAT-Q8): Stack conventions —** `~/.claude/rules/java.md` governs (more specific, path-scoped): Lombok (`@RequiredArgsConstructor`, `@Slf4j`, `@Builder`), Java `record` DTOs, constructor injection, `@ExtendWith(MockitoExtension.class)` unit tests. Overrides CLAUDE.md's "No Lombok." US1/US2 Dev/QA lanes originally grounded on "No Lombok" have been re-grounded to java.md in the refinement session.
> **Decision (FEAT-Q1): Cap unit —** both caps are a maximum cashback *amount* (not eligible-spend).
> **Decision (FEAT-Q2): Cap period —** BOTH a per-transaction cap AND a monthly cap apply per merchant.
> **Decision (FEAT-Q3): Cap aggregation —** tracked per customer, per merchant, per period.
> **Decision (FEAT-Q4): Currency —** single operating currency; multi-currency out of scope.
> **Decision (FEAT-Q5): Effective-dating —** config applies as of purchase time; earned cashback immutable; immediate-on-save.
> **Decision (FEAT-Q6): Rounding —** `BigDecimal`, 2 dp, HALF_UP; US3 reverses at the same scale/mode.
> **Decision (FEAT-Q7): Monthly window —** calendar month, resets 00:00 UTC on the 1st.

---

## User stories

### US1: Merchant cashback rate configuration   ✓ settled

**As a** rewards program administrator, **I want** to configure and maintain, per
merchant, a cashback rate plus a per-transaction cap and a monthly cap, **so that**
every cashback calculation uses correct, authoritative values and cannot exceed what
the business is willing to fund.
**Priority:** Must — US2 and US3 have no inputs without it; the caps are the only guardrails against unbounded liability.

#### Product Owner — what & why   ✓ settled
The rate and the two caps are the inputs to every cashback computation; without a
governed per-merchant source of truth, nothing downstream can earn or reverse
correctly. The caps are finance's primary lever to bound cashback liability per merchant.

**Acceptance criteria**
- **AC1** — Given a merchant with no config, when an admin creates one with a valid rate, per-transaction cap, and monthly cap, then it is persisted, associated with that merchant, and retrievable.
- **AC2** — Given an admin creating/updating a config, when the rate is outside the allowed range (BR2), then the change is rejected with a clear message and nothing is persisted.
- **AC3** — Given an admin creating/updating a config, when either cap is negative (BR3), then the change is rejected and nothing is persisted.
- **AC4** — Given a merchant with a config, when a consumer (US2/US3 or admin) requests it, then the currently effective rate, per-transaction cap, and monthly cap are returned.
- **AC5** — Given a merchant with an existing config, when an admin submits new valid values, then calculations after the change use the new values (FEAT-Q5) and prior earned cashback is not retroactively altered.
- **AC6** — Given a merchant, when its config is requested for any calculation moment, then exactly one effective rate and one effective pair of caps apply.
- **AC7** — Given a merchant with no config, when a consumer requests it, then the system reports "no configuration" distinctly (not a zero rate, not a not-found error).
- **AC8** — Given an admin creating a config, when any mandatory field (rate, per-transaction cap, or monthly cap — BR4) is omitted, then the change is rejected and nothing is persisted.
- **AC9** — Given a cap of zero, when cashback would otherwise be earned, then earnable cashback under that cap is zero and this is valid config, not an error.
- **AC10** — Given a config is created or changed, when saved, then who/when/before-after are recorded so finance/audit can reconstruct terms in force at any past date.
- **AC11** — Given a participating merchant, when an admin deactivates its cashback program, then no further cashback is earned, the action is distinct from a 0% rate / 0 cap, and configuration history is retained (US1-PO-Q5).
- **AC12** — Given a config is created for a merchant identifier that does not exist, when submitted, then it is rejected (US1-PO-Q7). _(added from QA traceability gap)_

**Business rules**
- **BR1** — A config is a rate plus two caps (per-transaction, monthly) keyed to a single merchant.
- **BR2** — Rate is a percentage ≥ 0 and ≤ 100% (US1-PO-Q1); 0% is valid; negatives invalid.
- **BR3** — Each cap is a non-negative cashback amount (FEAT-Q1); a negative cap is invalid.
- **BR4** — Rate and both caps are mandatory (US1-PO-Q2).
- **BR5** — Rate/caps stored as `BigDecimal` (rate as fraction, caps 2 dp), no floating point.
- **BR6** — A config change applies to purchases on/after its effective moment; never retroactive (FEAT-Q5).
- **BR7** — Exactly one effective rate + cap pair per merchant at any moment.
- **BR8** — Caps are in the program's operating currency (FEAT-Q4).
- **BR9** — A config references an existing merchant (AC12); catalogue management out of scope.
- **BR10** — Deactivation is an explicit, auditable state distinct from 0% / 0-cap (AC11).

**Open questions (PO)**
_None._

**Resolved questions (PO)**
> **Decision (US1-PO-Q1): Max rate —** 100%; higher requires separate sign-off.
> **Decision (US1-PO-Q2): Caps mandatory —** both caps mandatory; no absent/unlimited value.
> **Decision (US1-PO-Q3): Retention —** retain full change history for the audit period (finance to confirm duration); admin + finance/audit visibility.
> **Decision (US1-PO-Q4): Authorization —** rewards-admin role; admin approval sufficient (no dual-approval v1); changes audited (AC10).
> **Decision (US1-PO-Q5): Deactivation —** explicit state distinct from 0% / 0 cap (AC11, BR10).
> **Decision (US1-PO-Q6): Cap cross-validation —** none; a per-transaction cap above the monthly cap is allowed (it simply never binds first).
> **Decision (US1-PO-Q7): Unknown merchant —** reject config creation for a non-existent merchant (AC12), enforced via the Merchant FK (US1-DEV-Q2).
> **Decision (US1-PO-Q8): Reactivation —** allowed; resumes the last effective rate/caps unless the admin supplies new ones; history preserved.

#### Developer — how   ✓ settled
**Approach:** A single append-only, effective-dated version table `merchant_cashback_config`
serves effective-dating (AC5), single-effective-row (AC6), audit/history (AC10), and
deactivation (AC11) with one mechanism — no audit library. Reads go through a
point-in-time `findEffectiveConfig(merchantId, Instant)` — the seam US2/US3 depend on.
**Affected components** (`com.nazjara.cashbackrewards`): `MerchantCashbackConfig` entity;
`MerchantCashbackConfigRepository` (`findEffectiveConfig`); `MerchantCashbackConfigService`
(`@Service @RequiredArgsConstructor @Slf4j`, constructor injection); REST controller
(`@RestController @RequiredArgsConstructor`) + `record` request DTO + Bean Validation;
`ProblemDetail` error responses.
**Data model & API:** rate `DECIMAL(5,4)` fraction; per-transaction & monthly caps
`DECIMAL(19,2)`; `effectiveFrom` timestamp, `createdBy/At`, `status` (ACTIVE/DEACTIVATED).
"No config" = `Optional.empty()` → 404 ProblemDetail, distinct from a DEACTIVATED row.
POST/PUT to create/update; GET to retrieve effective config.
**Suggested stack:** no new dependencies; Spring Validation for AC2/AC3/AC8; a `Clock` bean
for deterministic effective-time; Lombok (`@RequiredArgsConstructor`/`@Slf4j`/`@Builder`)
and Java `record` request/response DTOs per `~/.claude/rules/java.md` (FEAT-Q8).
**Dependencies & sequencing:** none inbound; must land before US2/US3 (provides `findEffectiveConfig`).
**Risks & effort drivers:** correctness of the effective-dated query; concurrent edits to one merchant (AC6 uniqueness).

**Open questions (Dev)**
_None._

**Resolved questions (Dev)**
> **Decision (US1-DEV-Q4): Future-dating —** not supported in v1 (FEAT-Q5); `effectiveFrom` = now on save.
> **Decision (US1-DEV-Q1): Rate storage —** store as a fraction (`0.025`); multiplies directly in US2; present as percent at the API/UI edge only.
> **Decision (US1-DEV-Q2): Merchant reference —** a `Merchant` table EXISTS, pre-populated with sample merchants; configs FK against it (overrides the opaque-id suggestion). Merchant CRUD is out of scope; cashback can still be enabled/disabled per merchant. Grounds US1-PO-Q7 (reject unknown merchant) and US3.
> **Decision (US1-DEV-Q3): Audit actor —** record the current user as an actor field on the request now; swap to the security principal when auth lands.
> **Decision (US1-DEV-Q5): Deactivated-row values —** preserve the last active rate/caps on the row and gate purely on `status`, so reactivation (US1-PO-Q8) resumes them.
> **Decision (US1-DEV-Q6): Clock —** inject a shared UTC `Clock` bean for deterministic effective-time and month-boundary logic (shared with US2).

#### QA — how we prove it & what breaks it   ✓ settled
**Test strategy:** unit tests for validation rules (`@ExtendWith(MockitoExtension.class)`,
strict mocks); `@DataJpaTest` for the effective-dated query and history; `@SpringBootTest`
+ MockMvc for the create/reject/retrieve API. E2E deferred (no UI; API-level integration is
sufficient at this stage).
**Scenarios** (each traces to an AC)
- **AC1** → create with valid rate+caps → persisted and retrievable.
- **AC2/AC8** → rate > 100% / missing field → 400 ProblemDetail, nothing persisted.
- **AC3** → negative cap (`-0.01`) → 400, nothing persisted.
- **AC4** → retrieve returns current effective rate + both caps.
- **AC5** → change config; a purchase timestamped before the change still uses old values.
- **AC6** → only one effective row resolves at any instant.
- **AC7** → unconfigured merchant → distinct "no config" (404), not a zero rate.
- **AC9** → cap = 0 accepted as valid.
- **AC10** → audit fields (who/when/before-after) recorded on create and change.
- **AC11** → deactivate → subsequent earn is zero; row distinct from 0%/0-cap; history retained.
- **AC12** → create for unknown merchant → rejected.
**Edge / negative:** rate exactly 0% and exactly 100%; cap exactly 0; rate `100.01` → reject; update while config is in use; deactivate then reactivate (US1-PO-Q8).
**Non-functional:** concurrent edits to the same merchant (AC6 uniqueness under race); audit-trail completeness.

**Open questions (QA)**
_None._

**Resolved questions (QA)**
> **Decision (US1-QA-Q1): Audit scope —** log config *changes* (before/after) only; access/read logging is a separate compliance concern, out of scope.

---

### US2: Earn cashback on a purchase   ✓ settled

**As a** customer, **I want** to earn cashback on my purchases — the merchant's
configured percentage of the amount, subject to that merchant's per-transaction and
monthly caps — **so that** my rewards balance grows automatically each time I buy.
**Priority:** Must — the central earning mechanic; US3 reuses its calculation and balance.

#### Product Owner — what & why   ✓ settled
The core earning event that makes the program worth having. Correctness is a
financial-trust and liability concern. Calculation and dual-cap enforcement are
internal mechanics of this story.

**Acceptance criteria**
- **AC1** — Given a configured rate and both caps unreached, when a purchase is recorded, then cashback = (amount × rate), rounded HALF_UP to 2 dp, is credited.
- **AC2** — Given an existing rewards balance, when cashback is earned, then it is added to (not replacing) the balance.
- **AC3** — Given a computed cashback exceeding the per-transaction cap, when recorded, then credited cashback is limited to the per-transaction cap (partial earn).
- **AC4** — Given the month's accumulated cashback plus the new cashback would exceed the monthly cap, when recorded, then only the remaining monthly headroom is credited; once the monthly cap is reached, further purchases that month earn 0 while still succeeding.
- **AC5** — Given both caps apply, when a purchase is recorded, then credited cashback = min(uncapped cashback, per-transaction cap, remaining monthly headroom).
- **AC6** — Given the calendar-month boundary passes (00:00 UTC on the 1st), when the next purchase is recorded, then monthly accumulation has reset and the full monthly cap is available again.
- **AC7** — Given a merchant with no configured rate or a deactivated program, when a purchase is recorded, then no cashback is credited and the purchase still succeeds.
- **AC8** — Given a merchant rate of 0%, when a purchase is recorded, then no cashback is credited and the purchase succeeds.
- **AC9** — Given a purchase amount of zero or negative, when presented for earning, then no cashback is credited; a negative amount is invalid earning input, not a debit.
- **AC10** — Given a computed cashback more precise than 2 dp, when credited, then it is rounded HALF_UP and the rounded value is stored (no sub-unit carry).
- **AC11** — Given cashback is earned, when credited, then the credit is associated with the originating purchase and counts toward monthly accumulation, so US3 can reverse exactly the earned amount.
- **AC12** — Given the same purchase is submitted for earning more than once, when reprocessed, then cashback is credited only once (idempotent per purchase). _(added from QA traceability gap; implemented by Dev's unique `purchaseId`)_

**Business rules**
- **BR1** — Cashback rounded HALF_UP to 2 dp (FEAT-Q6); `BigDecimal`.
- **BR2** — Credited cashback never exceeds the per-transaction cap nor drives monthly accumulation past the monthly cap.
- **BR3** — No configured rate, or a deactivated program ⇒ zero cashback; purchase completes.
- **BR4** — Earning is a consequence of a purchase, never a precondition; a failed/zero earn must not roll back the purchase.
- **BR5** — Cashback credited immediately on purchase completion (US2-PO-Q4).
- **BR6** — Monthly accumulation tracked per customer, per merchant, per calendar month (FEAT-Q3/Q7).
- **BR7** — No minimum purchase threshold (US2-PO-Q2).
- **BR8** — Rate/caps applied are those in force at purchase time (FEAT-Q5).

**Open questions (PO)**
_None._

**Resolved questions (PO)**
> **Decision (US2-PO-Q1): Ceiling behaviour —** partial earn up to each cap; never reject.
> **Decision (US2-PO-Q2): Minimum purchase —** none.
> **Decision (US2-PO-Q3): Sub-unit rounding —** credit the rounded value; no fractional carry.
> **Decision (US2-PO-Q4): Credit timing —** immediately on purchase completion.
> **Decision (US2-PO-Q5): Deactivation mid-month —** already-accrued cashback stays credited; deactivation stops future earning only.
> **Decision (US2-PO-Q6): Amount ceiling —** reject non-positive amounts (AC9) and cap accepted amounts at a configurable maximum to bound `BigDecimal` growth and catch bad data.

#### Developer — how   ✓ settled
**Approach:** `CashbackEarningService` orchestrates; a pure `CashbackCalculator` handles
the AC1/AC10 rounding; the AC5 `min(uncapped, perTxnCap, monthlyHeadroom)` lives in one
place. Monthly accumulation is **derived** by summing an immutable `CashbackEntry` ledger
over a computed UTC month window — no scheduled reset job, which gives AC6 for free.
A running-total balance is stored. `purchaseId UNIQUE` provides both the US3 reversal
link (AC11) and idempotency (AC12). A pessimistic per-`(customer, merchant, month)` lock
resolves the AC4 cap race. Earning runs in its own `REQUIRES_NEW` transaction so a failed
or zero earn never rolls back the purchase (BR4).
**Affected components:** `CashbackEarningService` (`@Service @RequiredArgsConstructor @Slf4j`,
constructor injection), pure `CashbackCalculator`, `CashbackEntry` entity (ledger) + repository,
`RewardsBalance` entity + repository, an earn entry point (`record` request DTO carrying
`purchaseId`, customer, merchant, amount, timestamp) + Bean Validation.
**Data model & API:** `CashbackEntry(purchaseId UNIQUE, customer, merchant, purchaseAmount DECIMAL(19,2),
amount DECIMAL(19,2), earnedAt)` — `purchaseAmount` is the original purchase amount `P` persisted at
earn time so US3 can compute `X × R/P` from trusted data (US3 ripple, US3-DEV-Q1); `amount` is the
post-cap credited cashback. `RewardsBalance` running total `DECIMAL(19,2)`; monthly total via
`SUM(CashbackEntry.amount) − SUM(RefundReversal.clawbackAmount)` over the same
`(customer,merchant,month)` window — the reversal SUM is netted in so refunds restore headroom
(US3 ripple, US3-DEV-Q3); the earn ledger stays append-only.
**Suggested stack:** no new dependencies; shared UTC `Clock` bean; pessimistic lock via Spring Data;
Lombok (`@RequiredArgsConstructor`/`@Slf4j`/`@Builder`) and Java `record` DTOs per `~/.claude/rules/java.md` (FEAT-Q8).
**Dependencies & sequencing:** needs US1 `findEffectiveConfig`; provides `CashbackEntry(purchaseId, purchaseAmount)` to US3.
**US3 ripples (applied in refinement):** the original purchase amount `P` (`purchaseAmount`) is now persisted on `CashbackEntry` (US3-DEV-Q1) and the monthly-total query now nets the `RefundReversal` clawback SUM (US3-DEV-Q3) — both folded into the data model above.
**Risks & effort drivers:** concurrency on the monthly cap (lock scope vs throughput); rounding at the cap boundary; ledger-sum performance at scale.

**Open questions (Dev)**
_None._

**Resolved questions (Dev)**
> **Decision (US2-DEV-Q3): Time source —** shared UTC `Clock` bean; month window computed from it (AC6), no scheduled reset.
> **Decision (US2-DEV-Q6): AC4 atomicity —** pessimistic per-`(customer,merchant,month)` lock (answers the QA "for Dev" atomicity flag).
> **Decision (US2-DEV-Q1): Monthly total —** derive by ledger `SUM` (single source of truth); add a maintained counter only if profiling shows it hot.
> **Decision (US2-DEV-Q2): Lock granularity —** per-`(customer,merchant,month)`; high-volume contention is out of scope.
> **Decision (US2-DEV-Q4): Earn trigger —** synchronous service call from the purchase-completion path for v1; event-driven variant can come later.
> **Decision (US2-DEV-Q5): Amount/timestamp source —** caller supplies them on the earn request for now; formalise a Purchase source later.

#### QA — how we prove it & what breaks it   ✓ settled
**Test strategy:** unit for the calculator + `min`-of-caps + rounding
(`@ExtendWith(MockitoExtension.class)`, strict mocks); `@DataJpaTest` for balance and ledger
accumulation; `@SpringBootTest` for the earn flow; a dedicated concurrency test for the
monthly-cap race.
**Scenarios** (each traces to an AC, with exact `BigDecimal` expectations)
- **AC1** → 100.00 × 1.5% = 1.50 credited.
- **AC10** → a value needing rounding (e.g. 33.33 × 1% = 0.3333 → 0.33 HALF_UP) stored rounded.
- **AC3** → cashback above per-transaction cap → clipped to the cap.
- **AC5** → min(uncapped, per-txn cap, monthly headroom) — worked case min(3.00, 1.50, 2.00) = 1.50.
- **AC4** → monthly headroom partial credit, then 0 once the cap is reached.
- **AC6** → purchase at 2026-01-31T23:59:59.999Z vs 2026-02-01T00:00:00Z → accumulation resets.
- **AC7** → no config / deactivated → 0 credited, purchase succeeds.
- **AC8** → 0% rate → 0 credited.
- **AC9** → amount 0 or negative → 0 credited, no debit.
- **AC12** → same `purchaseId` twice → credited once.
**Edge / boundary:** cashback landing exactly on a cap; monthly headroom exactly 0.01; the
month-boundary instant; concurrent purchases racing the last of the monthly headroom;
deactivation mid-month (US2-PO-Q5).
**Non-functional:** concurrency/atomicity on the monthly cap (AC4); deterministic rounding.

**Open questions (QA)**
_None._

**Resolved questions (QA)**
> **Decision (US2-QA-Q1): Concurrency bar —** strictly never exceed the monthly cap under any interleaving (financial domain); the pessimistic lock (US2-DEV-Q6) makes this deterministically testable.

---

### US3: Reverse cashback on purchase refund   ✓ settled

**As a** rewards program operator (on behalf of the business), **I want** cashback
earned on a purchase to be clawed back when that purchase is refunded (fully or
partially), **so that** customers keep cashback only for spend they retained and the
business doesn't pay rewards on reversed revenue.
**Priority:** Must — a program that credits on purchase but can't reverse on refund is an exploitable financial leak.

#### Product Owner — what & why   ✓ settled
Cashback is a cost of a completed sale; without reversal, customers could earn on
net-zero spend. Keeps the balance an honest reflection of net earned rewards.

**Acceptance criteria**
- **AC1** — Given a purchase that earned cashback X, when fully refunded, then X is debited so net cashback for that purchase is 0.
- **AC2** — Given a purchase of amount P that earned X, when a partial refund R (R < P) is processed, then clawback = `X × R/P`, rounded HALF_UP to 2 dp, is debited (US3-PO-Q1).
- **AC3** — Given one or more partial refunds, when processed, then total clawback never exceeds X, and when cumulative refunds equal P total clawback equals X exactly (no residue).
- **AC4** — Given balance B and a refund reversing Y, when applied, then the balance becomes B − Y and the change is traceable to the originating refund.
- **AC5** — Given a reversal Y with balance B < Y, when applied, then the balance is reduced by the full Y and may go negative (US3-PO-Q2).
- **AC6** — Given the customer earned toward the merchant's monthly cap, when Y is reversed, then monthly accumulation is reduced by Y, restoring headroom (US3-PO-Q3). (Per-transaction cap has no persistent headroom.)
- **AC7** — Given a refund for a purchase with no associated earning, when processed, then no clawback occurs, balance unchanged, recorded as a no-op (US3-PO-Q5).
- **AC8** — Given a purchase whose cashback was cap-reduced, when refunded, then clawback is based on the amount actually credited (US3-PO-Q6).
- **AC9** — Given a refund event already applied, when received again, then no second clawback; distinct partials each apply once and accumulate (US3-PO-Q4).
- **AC10** — Given cumulative refunds would exceed the purchase amount, when processed, then total clawback is capped at X and the anomaly is flagged for ops (US3-PO-Q7).

**Business rules**
- **BR1** — Clawback reuses US2's calculation and the same merchant config; debits the balance US2 credits.
- **BR2** — Clawback for a purchase is bounded above by the cashback actually credited.
- **BR3** — A full refund (or cumulative refunds equal to the purchase) nets to zero cashback.
- **BR4** — Reversal is tied to a specific original earning/purchase.
- **BR5** — `BigDecimal`, 2 dp, HALF_UP — same as US2.
- **BR6** — Reversals are traceable to the triggering refund.
- **BR7** — Reversing cashback restores monthly-cap headroom (AC6).

**Open questions (PO)**
_None._

**Resolved questions (PO)**
> **Decision (US3-PO-Q1): Partial-refund method —** proportional to actually-credited cashback (`X × R/P`), rounding each partial, with a true-up on the closing refund so cumulative clawback equals X.
> **Decision (US3-PO-Q2): Insufficient balance —** allow the balance to go negative.
> **Decision (US3-PO-Q3): Cap headroom —** reversal restores the monthly-cap headroom.
> **Decision (US3-PO-Q4): Duplicate refunds —** each refund event uniquely identified, applied at most once; distinct partials accumulate.
> **Decision (US3-PO-Q5): Missing original earning —** no-op, not an error; recorded.
> **Decision (US3-PO-Q6): Capped original —** clawback based on the amount actually credited.
> **Decision (US3-PO-Q7): Over-refund —** cap total clawback at X; excess generates no further clawback and is flagged for ops.
> **Decision (US3-PO-Q8): Interim rounding drift —** acceptable; exact reconciliation guaranteed at close.
> **Decision (US3-PO-Q9): Refund scope —** purchase refunds only.

#### Developer — how   ✓ settled
**Approach:** A `CashbackReversalService` mirrors US2's earning path in reverse, reusing US2's
seams (`CashbackEntry` ledger, `RewardsBalance`, derived monthly-`SUM` accumulation, shared UTC
`Clock`, pessimistic `(customer,merchant,month)` lock) plus one immutable `RefundReversal`
ledger keyed by a unique `refundEventId`. The clawback ceiling `X` is READ from the persisted
post-cap `CashbackEntry.amount` for the `purchaseId` — never recomputed (settles AC8/BR2).
Partial clawback = `X × R/P` HALF_UP 2 dp; the closing refund (`ΣR` reaches `P`) is set to
`X − ΣC_before` as a true-up, so cumulative clawback = X exactly, no residue (AC3). Missing
earning → `NO_EARNING` no-op (AC7); over-refund → cumulative clawback capped at X, event
persisted `OVER_REFUND` + WARN (AC10); balance debit unguarded, may go negative (AC5). Headroom
is restored because the monthly total nets the reversal SUM (AC6).
**Affected components** (`com.nazjara.cashbackrewards`): `RefundReversal` entity (immutable;
`refundEventId` UNIQUE, `purchaseId`, `customer`, `merchant`, `refundAmount`/`clawbackAmount`
`DECIMAL(19,2)`, `status` {APPLIED, NO_EARNING, OVER_REFUND}, `reversedAt`) + repository;
`CashbackReversalService` (`@Service @RequiredArgsConstructor @Slf4j`); `RefundController`
(`POST /api/refunds`); `RefundRequest`/`RefundResult` `record` DTOs + Bean Validation; `400`
`ProblemDetail` for validation only (unknown purchase is the AC7 no-op, not a 404).
**Data model & API:** money `DECIMAL(19,2)`, `BigDecimal` 2 dp HALF_UP. `refundEventId` UNIQUE at
DB level = idempotency backstop (AC9). Monthly accumulation realised as
`SUM(CashbackEntry.amount) − SUM(RefundReversal.clawbackAmount)` over the same
`(customer,merchant,month)` window — earn ledger stays append-only, `purchaseId` UNIQUE intact.
`POST /api/refunds` is idempotent (same `refundEventId` returns the prior result).
**Suggested stack:** no new dependencies; reuse the `Clock` bean and US2's pessimistic lock;
Lombok/records per `~/.claude/rules/java.md`.
**Dependencies & sequencing:** lands after US2. **US2 ripples required:** (a) persist original
purchase amount `P` on `CashbackEntry` at earn time (for `R/P`); (b) extend US2's monthly-total
query to subtract the reversal SUM. US1 needed only transitively (X comes from the ledger).
**Risks & effort drivers:** true-up exactness at `ΣR = P`; idempotency race between lookup and
insert (DB UNIQUE is the real guard); double-count / lock-ordering when extending the monthly
SUM under US2's lock; negative-balance tolerance downstream; cross-month attribution (US3-DEV-Q4).

**Open questions (Dev)**
_None._

**Resolved questions (Dev)**
> **Decision (US3-DEV-Q1): Refund contract —** synchronous `POST /api/refunds`; caller supplies `refundEventId`, `purchaseId`, `refundAmount`, mirroring US2's earn request (US2-DEV-Q5). Persist the original purchase amount `P` on `CashbackEntry` at earn time (US2 ripple) so `R/P` uses trusted data.
> **Decision (US3-DEV-Q4): Cross-month attribution —** restore the **earning's** month: net the reversal against the originating `CashbackEntry.earnedAt` window (not `reversedAt`), so each month's accumulation stays net-of-refunds for spend earned that month. (Also settles US3-QA-Q1.)
> **Decision (US3-DEV-Q2): Locking —** the reversal shares US2's exact `(customer,merchant,month)` pessimistic lock, so earn and reverse serialise on monthly accumulation (required by the strict never-exceed bar, US2-QA-Q1).
> **Decision (US3-DEV-Q3): Reversal storage —** a separate immutable `RefundReversal` table; the monthly total subtracts its SUM. Preserves the append-only earn ledger and `purchaseId` UNIQUE and gives a refund-event-keyed audit trail. (Ripples the US2 monthly-total query — noted in US2 Dev.)
> **Decision (US3-DEV-Q5): Source of X (AC8) —** read `X` from the persisted post-cap `CashbackEntry.amount`; never recompute.
> **Decision (US3-DEV-Q6): Missing earning (AC7) —** persist `clawbackAmount = 0`, `status = NO_EARNING`, return 200; not an exception/404.
> **Decision (US3-DEV-Q7): Over-refund (AC10) —** cap cumulative clawback at X; persist `status = OVER_REFUND` + `@Slf4j` WARN; do not reject.
> **Decision (US3-DEV-Q8): Idempotency (AC9) —** DB UNIQUE on `refundEventId` is authoritative, with an app-level fast path and constraint-violation → existing-row reconciliation.
> **Decision (US3-DEV-Q9): True-up (AC3) —** closing refund clawback = `X − ΣC_before`; interim per-partial rounding drift accepted (US3-PO-Q8).
> **Decision (US3-DEV-Q10): Money types —** `DECIMAL(19,2)`, `BigDecimal` 2 dp HALF_UP (BR5).

#### QA — how we prove it & what breaks it   ✓ settled
**Test strategy:** unit (`@ExtendWith(MockitoExtension.class)`, strict mocks) for the clawback
calculator — proportional `X × R/P`, per-partial HALF_UP, the closing true-up, over-refund
cap-at-X, missing-earning no-op; `@DataJpaTest` for ledger/balance/monthly-SUM effects of a
reversal; `@SpringBootTest` + MockMvc for the refund API (full/partial/duplicate/no-op/over);
a concurrency test on US2's shared `(customer,merchant,month)` lock. Money asserted as exact
`BigDecimal`, 2 dp, HALF_UP.
**Scenarios** (each traces to an AC)
- **AC1** → X=1.50 fully refunded → debit 1.50; balance 1.50→0.00.
- **AC2** → P=100.00, X=1.50, R=25.00 → 1.50×25/100 = 0.375 → 0.38 HALF_UP.
- **AC3** → P=3.00, X=1.00, three R=1.00: 0.33 + 0.33 + true-up 0.34 = 1.00 exactly; and single R=P → X in one debit.
- **AC4** → balance 5.00→3.50, linked to the refund event (BR6).
- **AC5** → balance 0.50, Y=1.50 → −1.00 persisted (no clamp).
- **AC6** → monthly cap 2.00; earn 1.50 (headroom 0.50); reverse 1.50 (accumulation 0.00); next uncapped earn of 1.50 credits the FULL 1.50 (not clipped to 0.50) — proves headroom restored.
- **AC7** → refund with no earning → 0.00 no-op, balance unchanged.
- **AC8** → P=100.00, uncapped 1.50 but credited X=1.00; R=50.00 → 1.00×50/100 = 0.50 (basis is credited 1.00, not 0.75).
- **AC9** → same `refundEventId` twice → one clawback; distinct partials accumulate.
- **AC10** → P=100.00, X=1.50; R=100.00 → clawback 1.50; further R=0.01 → capped at X ⇒ 0.00, ops flag set.
**Edge / boundary:** residue at close (also X=0.10 over three partials); over-refund by exactly
0.01; no-op vs 404; duplicate event id; negative balance; cap-reduced basis; refund exactly on
X; month-boundary × headroom (earn `2026-01-31T23:59:59.999Z`, refund `2026-02-01T00:00:00Z` →
January window drops — see US3-DEV-Q4).
**Non-functional:** idempotency under retry/concurrent re-delivery (one clawback, backed by the
UNIQUE constraint); concurrency on US2's shared lock (refund+refund and earn+refund
deterministic); deterministic rounding with the true-up guaranteeing Σclawback = X.
**Traceability:** all of AC1–AC10 have ≥1 covering scenario (verified); no uncovered acceptance bar.

**Open questions (QA)**
_None._

**Resolved questions (QA)**
> **Decision (US3-QA-Q2): Anomaly-flag observability (AC10) —** provided by Dev's persisted `status = OVER_REFUND` field on `RefundReversal` (US3-DEV-Q7); tests assert on that queryable field, not on a log line.
> **Decision (US3-QA-Q3): Negative-balance bar (AC5) —** per US3-PO-Q2, a pure ledger fact: persist negative, no clamp; a later earn still credits normally against a negative balance.
> Inherits **US2-QA-Q1** (strict never-exceed): the shared lock makes reversal-vs-earn contention deterministically testable.
