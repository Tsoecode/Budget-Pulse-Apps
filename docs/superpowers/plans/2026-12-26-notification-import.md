# Notification Transaction Import Implementation Plan

> **For agentic workers:** Native execution in the current session.

**Goal:** Replace mailbox scanning with user-reviewed transaction suggestions extracted from Android bank/e-wallet notifications.

**Architecture:** A NotificationListenerService observes posted notifications. A recognized bank-app identity and conservative transaction parser must both accept a notification before a pending suggestion is stored. The Notifications screen provides import/dismiss controls; import converts explicitly identified foreign currency through the existing CurrencyRepository path and records an app notification/transaction. Unclassified content is discarded.

**Tech Stack:** Kotlin, Android NotificationListenerService, Room, Jetpack Compose, Coroutines, existing currency repository/parser.

**Spec:** User request and README.md.

## Global Constraints

- Never auto-import; recognized notices remain pending for user review.
- Only recognized bank/e-wallet app identity AND an unambiguous transaction parse may create suggestions.
- Do not guess a currency when absent or unsupported; never commit an unconverted foreign amount.
- Preserve existing transaction and notification history and provide a forward-only Room migration.
- Keep notification access user-granted and do not request broad notification permission.

## Review Focus

- Non-financial / OTP / promotion notices from bank apps are ignored.
- Ambiguous currency/amount/direction is not imported.
- Duplicate Android notification updates do not create duplicate suggestions.
- Missing exchange rates leave suggestions pending and report an actionable failure.
- Existing installed databases migrate without data loss.

---

### Task 1: Notification parsing and candidate tests

**Files:** Add `TransactionTextParser.kt` for generic notification text; add notification classifier tests.

- [x] Add tests for recognized clear debit/credit, ambiguity skip, unknown currency skip, and bank-app identity acceptance/rejection.
- [x] Run focused tests and confirm expected failures.
- [x] Implement minimal generic parsing/identity classifier, reusing existing conservative parser rules.
- [x] Run focused tests.

### Task 2: Durable pending suggestions and lifecycle

**Files:** Add pending entity/DAO/model/repository, update `AppDatabase.kt`, `AppContainer.kt`, transaction source model, add migration and tests.

- [x] Add repository/DAO tests for insert deduplication, observe, dismiss, and import state.
- [x] Run focused tests and confirm expected failures.
- [x] Implement persistence and migration without changing existing transaction rows.
- [x] Run focused database tests.

### Task 3: Android notification listener and currency-safe import

**Files:** Add notification listener and service/manifest setup; repository import conversion; tests.

- [x] Test candidate processing and foreign currency conversion/missing-rate behavior.
- [x] Run focused tests and confirm expected failures.
- [x] Implement service, package identity filtering, deduplication, parsing, queueing; convert at explicit import using current rates and existing converter.
- [x] Run unit tests and build.

### Task 4: Review UI and remove email-scan workflow

**Files:** Notifications UI, Settings screen/ViewModel, app startup, preferences/container, email workers/repository/dependencies and README/tests as applicable.

- [x] Add UI tests for pending Import/Dismiss and existing transaction notification display.
- [x] Run focused UI tests and confirm expected failures.
- [x] Replace email settings/scanning with notification-access status/action and pending review; remove email scheduling and mailbox credential flow while retaining safe legacy data migration.
- [x] Run full unit tests, debug build, and Android instrumentation-test compilation.
- [ ] Run connected instrumentation tests on a device; no device test was performed.

## Execution Notes

- Do not delete legacy email-derived transaction rows or historical in-app notifications.
- Preserve external IDs/source compatibility for existing records; new imports use a distinct notification source.
- Verify notification-service registration and access flow on Android; automated build alone does not prove OS-granted access.
