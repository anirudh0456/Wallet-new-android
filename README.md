# Wallet — independent Android project

A local-first expense tracker built from scratch. No bank connections, payment processing, transfers, cards, advertisements, subscriptions, or Pro tier. No authentication is implemented; all records are stored locally on the device.

## Stack
- Kotlin + Jetpack Compose + Material 3
- Room database for transactions and category budgets
- Repository + ViewModel architecture
- INR stored as integer paise
- GitHub Actions: unit tests, debug APK build, package/signature verification, artifact upload

## Build
Open in Android Studio with JDK 17. The GitHub Actions workflow uses Gradle 8.9 and Android SDK 35.

Package: `com.wallet.expensetracker`
