# BudgetPulse

BudgetPulse is an Android personal-finance app for recording income and expenses, tracking account balances, planning budgets, and reviewing spending. The app uses Kotlin and Jetpack Compose. Its navigation adapts between a phone bottom bar and larger-screen navigation chrome.

## Features and user flows

### First launch and profile

On a fresh install, the app opens with a welcome flow. The user enters a name and contact e-mail address, then chooses a home currency. The selected profile and app preferences are stored locally. When the stored login state is active, navigation starts at Home; otherwise, it starts at Welcome. Signing out returns the app to the welcome flow.

The Settings screen lets the user edit their profile, choose the visual theme, select the app currency, open Android notification-access settings, and clear transaction data.

### Accounts and balances

Accounts represent cash, bank, and card holdings. Each account has a name, type, color, and initial balance. Transactions belong to an account. The account balance is derived from the initial balance and the account's recorded income and expenses, rather than being an unrelated editable total.

The Home screen shows account summaries. Selecting an account opens its details and related transactions. The app protects transaction history when deleting an account by using a restrictive database relationship rather than cascading deletion.

### Transactions and history

A transaction has an account, type (income or expense), amount, category, note, timestamp, source, and optional external identifier. Manual entry is available from Home and History. The form can start in income or expense mode, and an existing transaction can be opened for editing. Transaction details can be opened from history, account details, notifications, and the dashboard.

Transactions are grouped by date in History. Users can review details, edit entries, or delete them. Categories are separated by transaction type. Expense categories include food, transport, shopping, bills, entertainment, health, education, travel, and other. Income categories include salary, bonus, and other income.

The transaction repository and Room DAOs provide the persistence path: screens call ViewModels, ViewModels call repositories, and repositories read or write Room-backed records. Database flows let screens update when local records change.

### Bank-notification transaction suggestions

BudgetPulse can listen to notifications from recognized banking and e-wallet apps after the user enables notification access in Android system settings. Transaction-like alerts with a clearly stated amount and currency are saved as pending suggestions, not imported automatically. The user reviews each suggestion and chooses Import or Dismiss. Ambiguous alerts and alerts without an explicit currency are ignored. Import converts foreign-currency amounts through the exchange-rate service and leaves suggestions pending if conversion cannot be completed safely.

The notification listener and transaction import share a lock with full-currency conversion, preventing an import from racing a conversion of stored finance data.


### Budgets and savings goals

Users can set monthly spending limits for expense categories and remove or edit those limits. Budget calculations compare the month's recorded expenses with each category limit. The Home screen surfaces budget progress, while the Budgets screen provides the controls for limits.

Savings goals have a name, target amount, and saved amount. Users can add a goal, update its saved funds, and delete it. Goal and limit records are stored locally in Room and are included when the app converts its stored amounts to a new currency.

### Statistics

The Stats screen summarizes income and expenses for a selected reporting period. It shows summary values, an income-versus-expense chart, and category spending shares. The calculations use the app's transaction records and selected date range, so changes to transactions flow into the reports.

### Currency rates and conversion

The Market screen shows exchange-rate status, a currency converter, and a list of rates. The app requests rates from ExchangeRate-API and has Frankfurter as a fallback source. Rate data is cached locally, and the interface can show when data is stale or unavailable.

Changing the app's preferred currency is a data conversion, not just a display-format change. The app first fetches a fresh rate and shows a preview with the source currency, target currency, factor, update label, and provider. If the user confirms, the conversion repository updates transactions, account balances, budgets, savings goals, notifications, and the monthly savings target. Room changes happen in one database transaction. A pending-operation record and a database marker allow the app to recover after interruption without applying the same conversion twice. The new preference is finalized after the stored values have been converted.

### News and financial tips

The Home screen can show finance-news items, and the Market/news experience presents feed content that can be opened in an embedded web page. The remote news source is fetched over HTTPS and parsed into title, source, link, publication time, and image information. The Tips screen presents built-in personal-finance guidance from app data.

### In-app notifications

The Notifications screen lists in-app activity for stored transactions and pending transaction suggestions parsed from bank notifications. Suggestions require user approval before import. Android notification access is granted by the user through system settings.

## How the app is organized

The project contains one Android application module, `app`. Main source files live under `app/src/main/java/com/budgetpulse/app`.

- `ui/` contains Compose screens, screen-specific ViewModels, navigation routes, shared UI components, and the app theme.
- `domain/model/` contains the app's finance and feed models.
- `domain/logic/` contains calculations and parsing rules, including budget calculations, currency conversion, transaction-text parsing, news-feed parsing, and CSV export.
- `data/local/` defines the Room database, entities, DAOs, and entity-to-domain mappings.
- `data/prefs/` contains DataStore-backed user preferences.
- `data/repository/` coordinates local persistence and remote data sources.
- `data/remote/` contains the exchange-rate API interfaces and news network source.
- `notifications/` contains the Android notification listener for bank-transaction suggestions.
- `di/` creates and supplies shared app dependencies through the app container.

The main request/data path is:

```text
Compose screen
    -> ViewModel (StateFlow UI state and user actions)
        -> Repository (app operations and coordination)
            -> Room / DataStore / remote source
```

Screens collect state with lifecycle-aware Compose collection. Room is the local source of truth for accounts, transactions, budgets, goals, news/rates cache, notifications, pending bank-notification transaction suggestions, and currency-conversion recovery data. DataStore holds user preferences such as profile, theme, and currency. Remote services provide exchange rates and news; the core finance records remain local.

Navigation uses typed routes. Home, History, Budgets, Stats, Market, Tips, and Settings are top-level destinations. Phone layouts show a compact bottom navigation bar, while larger windows use navigation suited to the available width. Detail and form routes carry IDs or form options as typed arguments.

## Technology

- Kotlin and Jetpack Compose with Material 3
- Navigation Compose with Kotlin-serializable typed routes
- Room for local relational data
- DataStore Preferences for app settings
- Android NotificationListenerService for on-device bank-notification transaction suggestions
- Retrofit, OkHttp, and Kotlin serialization for network requests and JSON
- Coroutines and Flow for asynchronous work and observable data
- Coil Compose for remote images

## Build requirements

- JDK 17
- Android SDK 35
- Minimum Android version: API 26
- Android Studio with a compatible Gradle and Kotlin toolchain

Open the project in Android Studio, let Gradle sync, and run the `app` configuration on an emulator or device. To build a debug APK from the project root:

```bash
./gradlew :app:assembleDebug
```

On Windows:

```bat
gradlew.bat :app:assembleDebug
```

## Data and service notes

- Finance records and app notifications are stored in the local Room database.
- Profile, theme, and currency preferences are stored locally using DataStore.
- Bank-notification suggestions require the user to enable Android notification access for BudgetPulse. Availability and notification formatting depend on the bank or e-wallet app.
- Exchange rates and news need network access. Rate conversion is blocked when a fresh rate cannot be obtained; stale rates are not accepted for the full currency conversion flow.
- Clearing transaction data is available in Settings. It is separate from uninstalling the app or clearing Android app storage.
- The release build enables R8 code shrinking and resource shrinking.

## Tests

The project includes JUnit and coroutine test dependencies, plus AndroidX and Compose UI test dependencies. Run the app's unit tests with:

```bash
./gradlew :app:testDebugUnitTest
```

Run connected Android tests on a configured emulator or device with:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## Current scope

The app provides local personal-finance tracking, exchange-rate conversion, feed-based news, and user-configured email import. It does not describe a bank-account API integration, cloud account synchronization, or push-notification service; those are not part of the current app manifest and source flow.
