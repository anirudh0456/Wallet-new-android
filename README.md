# Wallet — private, local-first money tracker

Wallet is an Android application for manually recording income and expenses in Indian rupees. It is built with Kotlin, Jetpack Compose, Material 3 foundations, Room, Coroutines, and Flow.

## Product experience

- Custom Wallet identity with an adaptive Android launcher icon, monochrome icon artwork, in-app mark, and Android system splash artwork
- First-run welcome screen explaining the product without requiring an account
- Original forest-and-mint design system with considered light and dark palettes
- System, light, and dark appearance preferences saved locally
- Floating five-item navigation for Home, Activity, Add, Budget, and Insights
- Home dashboard with tracked net balance, monthly income and spending, quick actions, budget pulse, and recent activity
- Searchable activity history with transaction type, date, category, and UPI/Cash filters
- Transaction creation and editing with amount validation, date selection, notes, and category selection
- Category budgets with month navigation, progress indicators, and near-limit / over-limit states
- Six-month cash-flow chart, current-month category breakdown, and UPI/Cash expense split
- JSON backup, validated JSON restore with explicit replacement confirmation, and CSV export
- Profile and settings screens with clear local-storage and privacy information

## Financial correctness

- Money is stored as integer paise in Room rather than floating-point values.
- Monetary parsing uses decimal arithmetic and rejects invalid or over-precision amounts.
- Rupee formatting supports Indian digit grouping and negative balances.
- Dashboard and insight totals are derived from the stored transaction list.
- Budget calculations cap progress visuals at 100% while retaining the actual over-budget amount.
- Restore validation checks transaction types, payment methods, amounts, categories, duplicate IDs, duplicate budget categories, record counts, and dates.
- Restore writes occur inside a Room transaction. Existing records are replaced only after the user confirms the operation.
- The existing Room schema version and v1-to-v2 migration are retained; this UI redesign does not require a destructive database migration.

## Privacy and product boundaries

Wallet is intentionally local-first. There is no account server or authentication provider configured, so the app does **not** pretend to offer online login, email verification, password recovery, cloud sync, or user accounts. No fake authentication screens are included.

Wallet does not link bank accounts, initiate UPI payments, transfer money, integrate credit cards, scan SMS, connect to payment gateways, or include ads, subscriptions, or Pro features. It records entries manually; it does not move money.

## Engineering

- Kotlin + Jetpack Compose
- Material 3 components with a custom Wallet theme and typography scale
- Room database, repository, ViewModel, Kotlin Coroutines and Flow
- INR amounts stored as integer paise
- Package: `com.wallet.expensetracker`
- JDK 17, Gradle 8.9, Android SDK 35

## Automated checks

The GitHub Actions workflow runs JVM unit tests, assembles the debug APK, checks the APK package ID, verifies the APK signature, and uploads the `Wallet-Android-APK` artifact.

Unit coverage includes decimal-to-paise conversion, Indian currency formatting (including negative values), overview totals, payment-method splits, category expense totals, budget thresholds, and monthly cash-flow aggregation.

The CI workflow does not replace an Android emulator or physical-device review. The Moto G45 5G has not been physically tested as part of this repository workflow.

## Build and download

To trigger a build manually:

1. Open the repository's **Actions** tab.
2. Select **Android CI**.
3. Choose **Run workflow** on the `main` branch.
4. After a successful run, download **Wallet-Android-APK** from the run's Artifacts section and extract `app-debug.apk`.

For a local build, use Android Studio with JDK 17 and Android SDK 35, then run:

```bash
gradle testDebugUnitTest assembleDebug
```
