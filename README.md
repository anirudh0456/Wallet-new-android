# Wallet — Android expense tracker

Wallet is a manual, local-first INR expense tracker built with Kotlin and Jetpack Compose.

## Features

- Home dashboard with net balance, income, expenses, and recent activity
- Add, edit, and confirm deletion of transactions
- Payment methods limited to **UPI** and **Cash**
- Activity filters for transaction type, category, month, and an exact calendar date
- Monthly category budgets with in-app 80% and exceeded-limit alerts
- Six-month income/expense chart and current-month category breakdown
- JSON backup and restore; restore is applied atomically
- CSV export for spreadsheet use
- Light and dark themes, with the selection saved locally
- Profile and Settings screens
- Room persistence with an explicit v1-to-v2 database migration

## Privacy and scope

- All transaction and budget records are stored in the on-device Room database.
- No sign-in or cloud account is configured.
- No bank linking, payment gateway, money transfer, credit card integration, Google Sign-In, ads, subscriptions, or Pro features.
- This app records transactions manually; it does not initiate or process payments.

## Technology

- Kotlin, Jetpack Compose, Material 3
- AndroidX Room + Kotlin Flow
- Repository and ViewModel architecture
- Amounts stored as integer paise to avoid floating-point money storage
- JDK 17, Gradle 8.9, Android SDK 35
- Package: `com.wallet.expensetracker`

## Build and download

GitHub Actions runs unit tests, assembles the debug APK, checks that the APK is non-empty, verifies the package ID and APK signature, and uploads the artifact **Wallet-Android-APK**.

To trigger a build manually:
1. Open the repository's **Actions** tab.
2. Select **Android CI**.
3. Choose **Run workflow** on the `main` branch.

After a successful run, download **Wallet-Android-APK** from the run's Artifacts section and extract `app-debug.apk`.

For a local build, open the repository in Android Studio with JDK 17 and Android SDK 35, then run `gradle testDebugUnitTest assembleDebug`.
