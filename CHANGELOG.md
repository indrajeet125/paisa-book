# Changelog

All notable changes to this project. Dates are when the change was committed.

Versions follow `MAJOR.MINOR.PATCH` (see `version.properties`).

## [2.0.0] — unreleased (being tested)

### Added
- Versioned builds: `bumpMajor` / `bumpMinor` / `bumpPatch` tasks; APKs copied to `apk/v<version>/`.
- Charts: category donut, income vs expenses, spending pace with budget line, account balances
  over 12 months, friend balances.
- Category management with custom colours.
- Fingerprint / face unlock on top of the PIN.
- Itemized bill splits with tax/tip/discount; on-device receipt scanning.
- Database schema v4 (itemized split items).

### Status
- Being built and tested; see [docs/progress.md](docs/progress.md).

## 2026-10-22

### Added
- Private license (all rights reserved) and GitHub issue templates.

## 2026-10-21

### Added
- Room database (schema v3) replacing the hand-written SQLite layer, with migrations from the
  original database. Money is stored in paise; an untouched copy of the old database is kept.
- Transactions (daily / calendar / monthly), stats, accounts, search.
- Friends, groups, shared expenses with equal / exact / percent / shares / adjustment splits,
  multiple payers, debt simplification, settle up.
- Budgets, recurring entries, templates, receipt photos, comments, activity feed.
- Backup export / import (replace or merge, safety copy, optional password), CSV export.
- PIN lock, weekly local reminder.
- English, Hindi, Bangla, Marathi, Telugu and Tamil.

### Changed
- Removed hard-coded personal account data from the code.
- Disabled Android cloud backup; the app has no internet permission.

### Fixed
- Importing a backup failed while clearing categories that had subcategories.
