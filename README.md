# Wallet — private, local-first money tracker

Wallet is an Android application for manually recording income and expenses in Indian rupees. It uses Kotlin, Jetpack Compose, Material 3 foundations, Room, Coroutines, and Flow.

## Product experience

- Original Wallet identity with adaptive launcher artwork, monochrome icon, in-app mark, and Android system splash branding
- First-run welcome screen without an account requirement
- Forest-and-mint visual identity with separate light and dark palettes
- System, light, and dark appearance preferences saved locally
- Floating five-item navigation: Home, Activity, Add, Budget, Insights
- Home dashboard with lifetime balance, monthly income and spending, quick actions, monthly budget pulse, and recent activity
- Searchable activity history with type, date, category, and UPI/Cash filters
- Transaction create/edit/delete with amount validation, date selection, notes, and category selection
- Historical category budgets keyed by both category and calendar month
- Month navigation, accurate month-specific totals, remaining amounts, and 80% / over-limit in-app budget states
- Six-month cash-flow chart, current-month category breakdown, and UPI/Cash expense split
- JSON backup, validated restore with explicit replace confirmation, and CSV transaction export
- Profile and settings with clear local-storage and privacy information

## Financial correctness and data safety

- Money is stored as integer paise in Room and parsed with decimal arithmetic.
- Rupee formatting supports Indian digit grouping, paise, and negative balances.
- Dashboard and analytics totals are derived from recorded transactions.
- Historical budgets use the composite key (category, monthKey), so a Food budget for one month does not leak into another.
- Room v2-to-v3 migration rebuilds the budget table with a month key and assigns pre-existing category limits to the current local calendar month. Transaction rows are preserved.
- JSON backup format v2 stores month keys. The restore parser remains compatible with v1 backups by assigning legacy unscoped budgets to the current month.
- Restore validates transaction fields, budget month keys, duplicate IDs/categories, payment methods, amount values, and record limits before an atomic Room transaction replaces local data.
- CSV exports use decimal INR amounts and quote text fields.
- Android Auto Backup is disabled; users control exports through the explicit backup action.

## Privacy and product boundaries

Wallet is intentionally local-first. No account server or authentication provider is configured, so Wallet does not pretend to offer online login, email verification, password recovery, cloud sync, or user accounts.

Wallet does not link bank accounts, initiate UPI payments, transfer money, integrate credit cards, scan SMS, connect to payment gateways, or include ads, subscriptions, or Pro features. It records entries manually; it does not move money.

## Engineering

- Kotlin + Jetpack Compose
- Material 3 components with a custom Wallet theme and typography scale
- Room database, repository, ViewModel, Kotlin Coroutines and Flow
- INR amounts stored as integer paise
- Package: `com.wallet.expensetracker`
- JDK 17, Gradle 8.9, Android SDK 35
- Database schema version 3, with explicit v1→v2 and v2→v3 migrations

## Automated checks

GitHub Actions runs JVM unit tests, starts an Android 15 / API 35 emulator for the Compose UI smoke test, assembles the debug APK, checks the package ID, verifies the APK signature, and uploads the `Wallet-Android-APK` artifact.

Unit tests cover money parsing/formatting, overview totals, UPI/Cash split, category totals, budget thresholds, month-key boundaries across years, calendar-month range boundaries, and monthly cash flow. The emulator smoke test covers first-run onboarding, adding a transaction, opening Activity, and changing the appearance theme.

The emulator workflow is a CI emulator check, not a physical Moto G45 test. Real-device performance, long-session behavior, and visual screenshot review on the Moto G45 5G still require a manual device pass.

## Build and download

To trigger a build manually:

1. Open the repository's **Actions** tab.
2. Select **Android CI**.
3. Choose **Run workflow** on the `main` branch.
4. After a successful run, download **Wallet-Android-APK** from the run's Artifacts section and extract `app-debug.apk`.

For a local build, use Android Studio with JDK 17 and Android SDK 35:

```bash
gradle testDebugUnitTest assembleDebug
```
