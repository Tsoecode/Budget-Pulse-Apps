# ListenerARB Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let users select exact installed bank-app packages and improve notification capture, extraction, reconnect recovery, and deduplication while retaining BudgetPulse's existing review-before-import transaction flow.

**Architecture:** Integrate the copied `ListenerARB` source into the existing Android app, but keep a single registered `NotificationListenerService`. Adapt the ListenerARB service's capture callback/Flow boundary to BudgetPulse's pending-transaction parser and repository; use exact package selection as the gate before parsing. Keep retryable raw logs and monitored package settings in ListenerARB's separate `listener_arb.db`; do not alter BudgetPulse's finance database schema. Android and OEM policy can still stop or delay background work, so describe this as best-effort resilient capture, not guaranteed uninterrupted 24/7 operation.

**Tech Stack:** Kotlin, Android `NotificationListenerService`, Jetpack Compose, Room, Kotlin coroutines, WorkManager, existing BudgetPulse parser/pending transaction repository.

**Spec:** `ListenerARB/PRD_ListenerARB.md`; source/reference implementation: `ListenerARB/src`, `ListenerARB/manifest/AndroidManifest_snippet.xml`, `ListenerARB/gradle/dependencies_snippet.gradle.kts`.

## Global Constraints

- PRD minimum Android: Android 9.0 (API 28); current BudgetPulse `minSdk` is 26. Do not silently raise the app minimum; implement compatible behavior or obtain product-owner approval for changing the minimum.
- PRD target Android: Android 14–16+ (API 34–37); current BudgetPulse `targetSdk` is 35. Verify all manifest and foreground-service choices against this target and supported OS versions.
- Keep exactly one `NotificationListenerService` registration and one notification-to-pending-transaction path.
- Keep raw notifications local; never forward to Telegram or another remote service.
- Do not automatically import a notification. Continue routing recognized transactions to the existing pending-review flow.
- Never infer transaction currency where notification text does not provide it.
- Preserve the current Room schema and existing user data through explicit migrations; do not use destructive migration.
- Exact package allowlisting must be the only bank-app identity gate. App label/body keyword matches must not enable unselected apps.
- Listener resilience is best effort; never promise Android/OEM can guarantee continuous background execution.

## Review Focus

- Notification body exists only in `EXTRA_BIG_TEXT`, `EXTRA_TEXT_LINES`, or `MessagingStyle`: test full text reaches the existing parser without ellipsis.
- Unselected app includes a bank keyword in title/body: test it is rejected by exact package check.
- Bank notification is reposted or recovered repeatedly: test idempotent capture and no duplicate pending suggestion/log within configured window.
- Listener reconnects while an eligible bank notification remains active: test catch-up captures it once, with the PRD's 5-second grace.
- Notification contains OTP/PIN/password or resembles a group summary/ongoing service: test sensitive and metadata filters suppress capture.

---

## File Structure

**Integrate from `ListenerARB/src/com/arb/listener/`:**
- `ListenerArb.kt`: module initialization/configuration entry point; adapt callbacks to app lifecycle.
- `data/MonitoredApp*.kt` and `InstalledAppsRepository.kt`: exact package preferences and installed launcher-app list.
- `data/CapturedLog*.kt`, `ListenerArbDatabase.kt`: raw local notification capture storage, with explicit ownership/schema decisions before enabling a second Room DB.
- `extractor/NotificationExtractor.kt`, `NotificationFilter.kt`: multi-field text extraction, metadata/sensitive/summary filters and hashes.
- `service/ArbNotificationListenerService.kt`, `ListenerStatusTracker.kt`, `ListenerReconnectPolicy.kt`: consolidate with the current `BankNotificationListener` rather than register a parallel service.
- `service/ArbKeepAliveService.kt`, `service/ArbBootReceiver.kt`, `worker/ListenerWatchdogWorker.kt`: add only after confirming platform and Play-policy compatibility.
- `ui/BankAppPickerViewModel.kt`, `ui/BankAppPickerScreen.kt`: provide exact installed-app selection in Settings.

**Modify existing BudgetPulse files:**
- `app/src/main/AndroidManifest.xml`: replace/update existing listener declaration; add only validated permissions, service/receiver declarations, and launcher `<queries>`.
- `app/build.gradle.kts`, `gradle/libs.versions.toml`: add only missing WorkManager/lifecycle dependencies, using the project's version catalog and existing Room/coroutines versions.
- `app/src/main/java/com/budgetpulse/app/BudgetPulseApp.kt`: initialize integration once with application context and connect raw capture to the existing parser/repository.
- Existing Settings screen/navigation: add bank package picker, selected/monitoring state, notification-access entry, and clear permission/restriction guidance.
- Existing notification parser/listener/pending repository: accept extracted title/body, preserve source package and post time, and persist retryable results without bypassing review.
- Existing Room database/migrations if raw logs or monitored packages are stored there: increment schema version and add forward migration; alternatively keep ListenerARB's separate database only if data lifecycle, transactions, and initialization are explicitly tested.
- Unit/instrumentation tests: parser handoff, exact package filter, extraction/filter/dedup/reconnect, picker selection, migrations, and end-to-end pending review.

## Task 1: Resolve Integration Boundaries and Platform Compatibility

**Files:** `ListenerARB/PRD_ListenerARB.md`, copied ListenerARB reference sources, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml` (read/verify before edits).

**Interfaces:**
- Consumes: current BudgetPulse listener `BankNotificationListener`, `NotificationTransactionParser`, `PendingTransactionRepository`, database version 6, minSdk 26/targetSdk 35.
- Produces: a documented integration map identifying the single service class, database ownership, dependencies, permissions, and any PRD incompatibility. No behavior change in this task.

- [ ] **Step 1: Inventory interfaces and compare source to PRD.** Record the actual package/class names, DB ownership, WorkManager calls, manifest requirements, minimum API use, callback behavior, and absent or contradictory requirements. Confirm every selected source file is present.
- [ ] **Step 2: Verify Android platform constraints.** Check Android 13 notification permission, Android 14+ foreground service type and permission, receiver exported requirements, notification listener rebind API, and background-start restrictions against targetSdk 35. Mark any unsupported or policy-sensitive behavior for owner decision.
- [x] **Step 3: Decide data ownership before implementation.** Keep captured logs and monitored packages in ListenerARB's separate `listener_arb.db`; preserve BudgetPulse's finance database schema. Initialize the standalone database lazily/safely from the single service and host integration.
- [x] **Step 4: Verify inventory output.** Integration will replace the existing listener registration with ListenerARB's service and use the existing parser/pending flow. The app already uses Room 2.6.1 and coroutines; add WorkManager only if the worker is retained. Keep minSdk 26 via API guards, targetSdk 35, and check foreground-service restrictions at runtime.

**Task 1 Result:** The copied ListenerARB source set is present. `ListenerArb.init` owns `listener_arb.db`; the PRD snippets require one listener service, a `specialUse` foreground service, boot receiver, launcher `<queries>`, and WorkManager. Integration keeps raw capture in the separate DB and does not migrate the finance DB. The task transitions below are executed directly because this environment does not include the plan skill's helper scripts.

## Task 2: Implement Exact Installed-App Selection

**Files:** ListenerARB `MonitoredAppEntity.kt`, `MonitoredAppDao.kt`, `MonitoredAppRepository.kt`, `InstalledAppsRepository.kt`, picker ViewModel/Compose screen; BudgetPulse Settings and navigation; tests for repository/ViewModel.

**Interfaces:**
- Consumes: integration map from Task 1 and installed launcher-app records with exact `packageName` and display label.
- Produces: reactive selected-app state plus `setMonitored(packageName: String, appLabel: String, enabled: Boolean)` and an exact `getByPackage(packageName: String)` lookup used by the listener.

- [ ] **Step 1: Write tests** for initially unselected apps, enabling/disabling an exact package, persistence across repository recreation, and a similarly named unselected app remaining disabled.
- [ ] **Step 2: Run the focused tests and confirm they fail** because selection/persistence behavior is not integrated.
- [ ] **Step 3: Implement app discovery and persisted exact package selection.** Respect Android package visibility declarations; do not use fuzzy app-name matching for capture eligibility.
- [ ] **Step 4: Add a Settings picker** with loading, empty, and error states, app label/icon, and selected state. Do not auto-enable every installed app.
- [ ] **Step 5: Run focused tests and compile the app.** Confirm saved selection survives reload and the screen exposes the selected package state.

## Task 3: Integrate Capture Service and Robust Notification Extraction

**Files:** ListenerARB extractor/filter/service sources; existing `BankNotificationListener.kt`; manifest; extractor/service unit tests.

**Interfaces:**
- Consumes: exact monitored-package lookup from Task 2 and `CapturedLogEntity(packageName, appLabel, title, body, postTime, capturedAt, dedupHash, processedByHost)`.
- Produces: one registered listener that filters unselected packages and metadata, extracts complete notification text, stores eligible raw logs, and emits each new captured log through one suspendable host boundary.

- [ ] **Step 1: Write tests** for exact package filtering, own-package/ongoing/foreground/group-summary rejection, long text, MessagingStyle, `EXTRA_BIG_TEXT`, `EXTRA_TEXT_LINES`, `EXTRA_TEXT`, `EXTRA_SUB_TEXT`, and sensitive OTP/PIN/password filtering.
- [ ] **Step 2: Run focused tests and confirm the unsupported extraction/filter cases fail.**
- [ ] **Step 3: Implement multi-field extraction and conservative filters** with the PRD order MessagingStyle → `EXTRA_BIG_TEXT` → `EXTRA_TEXT_LINES` → `EXTRA_TEXT` → `EXTRA_SUB_TEXT`; avoid truncating bodies.
- [ ] **Step 4: Consolidate service registration.** Either adapt the current `BankNotificationListener` to the ListenerARB pipeline or replace it with the ListenerARB class; do not leave both registered. Keep exact package lookup ahead of content parsing.
- [ ] **Step 5: Run extractor/service tests and manifest merge/build checks.** Verify one and only one service has the notification-listener action.

## Task 4: Persist Raw Logs, Deduplicate, and Handoff to Pending Review

**Files:** captured-log entity/DAO/database/repository; `ListenerArb.kt`; BudgetPulse `BudgetPulseApp.kt`, parser, pending repository; migration tests and handoff unit tests.

**Interfaces:**
- Consumes: `CapturedLogEntity` from Task 3 and existing `NotificationTransactionParser.parse(packageName, appName, title, text)` plus `PendingTransactionRepository.suggest(item)`.
- Produces: exactly-once best-effort processing by SHA-256 normalized package/title/body, memory LRU plus persisted lookup within configured default `90_000L` window; unprocessed logs remain retryable, while successfully parsed records become pending suggestions and are marked processed only after successful persistence.

- [ ] **Step 1: Write tests** for duplicate notifications under 90 seconds, identical body from distinct packages, failed parser/repository handoff staying unprocessed, successful handoff creating one pending suggestion, and repeated callback not creating duplicates.
- [ ] **Step 2: Run tests and confirm expected failures.**
- [ ] **Step 3: Implement two-layer deduplication and durable capture.** Use an atomic/unique DB operation or transaction to close concurrent duplicate races; retain unprocessed rows for retry.
- [ ] **Step 4: Connect the host handoff.** Parse the captured full body using the existing parser, preserve exact source package and notification post timestamp, and do not import transactions automatically.
- [ ] **Step 5: Add and test the required forward Room migration** if the chosen data-ownership design changes the existing app DB; verify existing transaction rows and legacy enum values survive.
- [ ] **Step 6: Run the repository/handoff/migration tests.** Verify successful pending-item creation and raw-log processed flag are consistent after restart.

## Task 5: Reconnect, Catch-Up, and Lifecycle Resilience

**Files:** ListenerARB `ListenerStatusTracker.kt`, `ListenerReconnectPolicy.kt`, `ArbKeepAliveService.kt`, `ListenerWatchdogWorker.kt`, `ArbBootReceiver.kt`; manifest; scheduler/status tests.

**Interfaces:**
- Consumes: one listener from Task 3, selected package settings, and retryable durable log handoff from Task 4.
- Produces: observable connected/disconnected state, soft rebind then force-rebind policy with a 2-minute cooldown, active-notification catch-up since disconnect time minus 5 seconds, best-effort 10-second in-process watchdog, 15-minute WorkManager backup, and boot/package-update recovery where Android permits.

- [ ] **Step 1: Write deterministic policy tests** for soft-rebind first, force-rebind only after policy threshold, 2-minute cooldown, reset on connection, and catch-up boundary at disconnect minus 5 seconds.
- [ ] **Step 2: Run policy tests and confirm failures.**
- [ ] **Step 3: Implement reconnect policy/state and active notification catch-up.** Ensure replay passes through the same package, metadata, sensitive, and dedup filters.
- [ ] **Step 4: Add watchdog, foreground service, and boot receiver only if Task 1's compatibility review approves them.** Respect Android background-start limits and runtime notification permission; do not claim they guarantee uptime.
- [ ] **Step 5: Run unit tests, manifest/build checks, and test worker scheduling constraints.** Verify restart/catch-up cannot bypass package selection or create duplicates.

## Task 6: Permission UX and End-to-End QA

**Files:** Settings/UI status; manifest; `app/src/test` and `app/src/androidTest` notification capture/pending review tests; ListenerARB integration documentation.

**Interfaces:**
- Consumes: picker selection, listener status, notification access and Android 13+ notification permission state, and durable pending flow.
- Produces: clear permission/settings guidance and six PRD QA scenarios with concrete automated coverage where possible and device procedures where OS behavior cannot be simulated.

- [ ] **Step 1: Write UI/instrumentation tests** for listener access disabled/enabled, no bank apps installed, no bank app selected, one app selected, and pending item review/import/dismiss behavior.
- [ ] **Step 2: Run tests and confirm permission/status states are covered.**
- [ ] **Step 3: Implement permission/settings guidance** for notification access and Android 13+ runtime notification permission if foreground service is enabled; explain sideload restricted-settings steps without implying the app can grant access itself.
- [ ] **Step 4: Add device QA procedure** for PRD cases: wrong-app false positive, long text, OTP suppression, dedup, reconnect catch-up, and reboot. Include OEM-specific manual setup as best effort, not a test guarantee.
- [ ] **Step 5: Run full unit tests, Android-test compilation/tests available on the connected device, and install/launch smoke test.** Verify listener access state, one service registration, app remains alive, and no fatal exception. Record unavailable OEM/real-bank conditions rather than claiming them passed.

## Acceptance Criteria

- User-selected exact bank packages are the only packages eligible for parsing; unselected apps with matching text are ignored.
- Complete notification content is extracted from the PRD-supported Android extras/styles and passed to the current parser.
- Sensitive, ongoing, foreground-service, group-summary, own-app, and summary notifications are excluded as specified.
- Eligible logs are stored locally, deduplicated across reconnect/repost within the configured window, and retryable until host handoff succeeds.
- A successfully parsed bank alert becomes a pending transaction suggestion and still requires explicit user import.
- Existing BudgetPulse data survives schema changes; listener access and monitoring state are visible and actionable in Settings.
- There remains exactly one notification listener service and no remote notification transmission.
- Build/tests and a connected-device smoke test pass; Android/OEM uptime is described as best effort, never guaranteed.
