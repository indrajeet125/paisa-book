# Expense Tracker

![Version](https://img.shields.io/badge/version-2.0.0-2a78d6)
![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7f52ff?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4)
![Offline](https://img.shields.io/badge/data-100%25%20on%20device-555555)
![Languages](https://img.shields.io/badge/languages-6-eb6834)
![License](https://img.shields.io/badge/license-private-lightgrey)

Expense Tracker is a private Android app that combines a personal money manager (accounts,
income, expenses, budgets, stats) with Splitwise-style expense sharing (friends, groups, splits,
settle up). It works fully offline: no account, no server, and your data never leaves the phone.

**Move to a new phone** with one backup file · **Six languages** · **PIN and fingerprint lock**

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

## Supported Android versions

| | |
|---|---|
| Oldest supported | **Android 7.0 Nougat** (API 24) |
| Newest (target) | **Android 16** (API 36) |
| Works on | Every version in between: 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 |
| Phones | ARM phones (64-bit and 32-bit); tablets and landscape supported |
| Newer-Android extras | Notification permission prompt on Android 13+; everything else works the same on all versions |

## Build

Requirements: JDK 17+, Android SDK (compileSdk 36). On a slow PC, run one Gradle process at a time.

```bash
./gradlew assembleDebug                 # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest             # unit + Robolectric tests
./gradlew assembleDebug testDebugUnitTest --no-daemon   # both, frees memory afterwards
```

## Versions and APKs

The version lives in [version.properties](version.properties) as `MAJOR.MINOR.PATCH`:

| Bump | Command | When |
|---|---|---|
| Major | `./gradlew bumpMajor` | big or incompatible change (e.g. data older versions cannot read) |
| Minor | `./gradlew bumpMinor` | new feature |
| Patch | `./gradlew bumpPatch` | bug fix |

`versionCode` is computed as `MAJOR × 10000 + MINOR × 100 + PATCH`, so Android always sees a newer
number. Every `assembleDebug` / `assembleRelease` also copies the APK to
`apk/v<version>/ExpenseTracker-v<version>-<debug|release>.apk`, so older builds stay available
side by side (the `apk/` folder is not committed). Note each version in [docs/CHANGELOG.md](docs/CHANGELOG.md).

## Project structure

```
app/src/main/java/com/example/expensetracker/
├── domain/   pure Kotlin: models, money, splits, balances, reports, recurrence, receipt parser
├── data/     Room database, migrations, repositories, backup, settings, security, files
├── ui/       Jetpack Compose screens and the shared AppViewModel
├── i18n/     translatable text helpers and built-in name translation
└── work/     daily background job (recurring entries, reminders)
app/schemas/  exported Room schemas (one JSON per version, used to review migrations)
docs/         architecture, feature inventory, implementation plan
```

## Branches, releases and CI

| Branch / tag | Purpose |
|---|---|
| `feature/upgrade` | All new features (long-lived) |
| `bugfix/<name>` | One fix each; deleted after release |
| `test` | What is being tested on a phone; each round tagged `vX.Y.Z-rc.N` |
| `main` | Released versions only; each release tagged `vX.Y.Z` |

Flow: `feature/upgrade` or `bugfix/*` → build passes on the PC → `test` (+ rc tag) → phone test →
`main` (+ release tag). Versions: MINOR for features (3.2.0), PATCH for fixes (3.1.1).

GitHub Actions (`.github/workflows/ci.yml`) runs unit tests, lint and a debug build:

| Event | CI runs? |
|---|---|
| Push to `test` or `main`, a `v*` tag, a pull request | ✅ |
| Manual: Actions → CI → Run workflow (any branch) | ✅ |
| Everyday push to `feature/*` or `bugfix/*` (built on the PC instead) | ❌ |
| Push that changes only documentation (`*.md`, `docs/`, issue templates) | ❌ |

A CI result never merges or releases anything by itself; it only marks the commit ✅ or ❌.
The debug APK from CI is signed with a throwaway key: use it for checking, not for updating an
installed app.

## Documentation

| File | What it is for |
|---|---|
| [docs/FEATURES.md](docs/FEATURES.md) | Everything the app does, by screen, with its test status |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | What changed in each version |
| [docs/architecture.md](docs/architecture.md) | Layers, data model, migrations, money rules, backup format |
| [docs/compatibility.md](docs/compatibility.md) | Supported devices, how the numbers are worked out |
| [docs/PHONE-TEST.md](docs/PHONE-TEST.md) | Everything to check on a phone before a release |
| [docs/play-store/](docs/play-store/README.md) | Google Play: checklist, privacy policy, data safety, permissions, listing in 6 languages |
| [docs/SECURITY.md](docs/SECURITY.md) | How data is protected, how to report a problem |
| [CLAUDE.md](CLAUDE.md) | Rules for the coding assistant working on this project |
| [LICENSE.md](LICENSE.md) | All rights reserved |
