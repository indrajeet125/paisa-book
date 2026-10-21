# Expense Tracker

A private, offline Android app that combines a personal money manager (accounts, income,
expenses, budgets, stats) with Splitwise-style expense sharing (friends, groups, splits,
settle up). All data stays on the phone.

## Features

**Money manager**
- Income, expenses and transfers across cash, bank, card and savings accounts
- Daily, calendar and monthly views; search with filters
- Stats: spending by category (donut chart), income vs expenses, spending pace, balances over time
- Monthly budgets (total and per category)
- Recurring entries, templates, receipt photos
- Categories with your own names, icons and colours

**Expense sharing**
- Friends and groups (local only; they don't need the app)
- Split equally, by exact amounts, percentages, shares, adjustments or bill items
- Multiple payers, tax/tip/discount handling, receipt scanning on the phone
- Balances, simplified debts, full or partial settle up, activity feed, comments

**Privacy and data**
- No account, no server, no internet permission, excluded from Android cloud backup
- PIN lock with fingerprint / face unlock
- Backup file (optionally password-encrypted) to move data to another phone; CSV export

**Languages:** English, हिन्दी, বাংলা, मराठी, తెలుగు, தமிழ் (switch under More → Language)

## Build

Requirements: JDK 17+, Android SDK (compileSdk 36). On a slow PC, run one Gradle process at a time.

```bash
./gradlew assembleDebug                 # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest             # unit + Robolectric tests
./gradlew assembleDebug testDebugUnitTest --no-daemon   # both, frees memory afterwards
```

## Project structure

```
app/src/main/java/com/example/expensetracker/
├── domain/   pure Kotlin: models, money, splits, balances, reports, recurrence, receipt parser
├── data/     Room database, migrations, repositories, backup, settings, security, files
├── ui/       Jetpack Compose screens and the shared AppViewModel
├── i18n/     translatable text helpers and built-in name translation
└── work/     daily background job (recurring entries, reminders)
app/schemas/  exported Room schemas (one JSON per version, used to review migrations)
docs/         architecture, feature inventory, implementation plan, progress
```

## Documentation

- [docs/progress.md](docs/progress.md): what is verified, what is unverified, and what is pending
- [docs/architecture.md](docs/architecture.md): data model, migrations, money rules, backup format
- [docs/feature-inventory.md](docs/feature-inventory.md): features and acceptance criteria
- [CHANGELOG.md](CHANGELOG.md) · [SECURITY.md](SECURITY.md) · [LICENSE.md](LICENSE.md)
