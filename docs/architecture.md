# Architecture — local-first money tracking and expense sharing

## 1. Stack (kept from the existing project)

Kotlin 2.2 · Jetpack Compose Material 3 · Navigation 3 · Coroutines/Flow · AGP 9.0.1 · minSdk 24.
No reason to change the stack: it is already a modern single-activity Compose app.

## 2. Database choice: Room over SQLite

| Option | Verdict |
|---|---|
| Keep hand-written `SQLiteOpenHelper` | Works, but every query, migration, cursor mapping and change notification is manual. The current code already shows the cost: destructive `onUpgrade`, whole-table re-reads, no FKs. |
| **Room (SQLite)** — recommended | Already declared in `gradle/libs.versions.toml`. Compile-time-checked SQL, `@Transaction`, foreign keys, indices, Flow queries that re-emit only on relevant table changes, versioned `Migration` objects and migration tests (`MigrationTestHelper`). Same SQLite file on disk, so existing data can be migrated. |
| DataStore | Used only for small preferences (theme, language, main currency, lock). |

Risk: Room needs KSP; KSP must support AGP 9's built-in Kotlin. Step 1 of the plan verifies this in
isolation. Fallback if it does not build: keep `SQLiteOpenHelper` but with explicit versioned
migrations, FKs and transactions behind the same repository interfaces — the rest of the design is
unchanged.

## 3. Layers

```
ui/        Compose screens + ViewModels (state in, events out). No SQL, no money math.
domain/    Pure Kotlin, no Android imports. Money, split calculators, balance engine,
           debt simplifier, validators, recurrence. 100 % unit-tested on the JVM.
data/      Room entities + DAOs, repository implementations, backup/import, migrations.
```

Repository interfaces live in `domain/` (`AccountRepository`, `TransactionRepository`,
`PeopleRepository`, `SharedExpenseRepository`, `BackupRepository`, …). ViewModels depend only on
these interfaces, so tests use in-memory fakes. Manual DI through `ExpenseTrackerApp` (an
`AppContainer`); no Hilt needed at this size.

## 4. Money rules

- `Money(minor: Long, currency: String)` — amounts are integer minor units (paise, cents; JPY has 0 decimals). No `Double` anywhere in financial paths.
- Parsing user input goes through `BigDecimal` → minor units, rejecting extra decimals.
- Arithmetic between different currencies throws; conversion is an explicit step with a stored rate.
- Exchange rates: `exchange_rate(from, to, rate as decimal string, enteredAt, source='MANUAL')`. Conversion = `BigDecimal` multiply, `HALF_EVEN` rounding to target minor units. The UI always labels them "manual rate".
- Splitting uses the **largest-remainder method**: compute floor shares, then hand out the leftover minor units one at a time in a deterministic order (by largest fractional part, ties by participant order). Shares always sum exactly to the total.

## 5. Ledger as source of truth

Nothing stores a balance. Balances are derived:

- **Account balance** = opening balance + Σ income − Σ expense ± transfers + Σ account-linked shared payments/settlements.
- **Person balance (vs. me)** = Σ over non-deleted shared expenses of (what they paid − their share), restricted to the pair, plus settlements.
- **Group balances** = per member net = Σ paid − Σ owed + settlements, within the group. Net balances always sum to 0 per currency (asserted in tests).
- Debts are never netted across currencies automatically.

Edits rewrite the expense's payer/share rows inside one transaction and bump `updatedAt`; balances
change automatically because they are recomputed. Deletes are **soft** (`deletedAt`), excluded from
balances, kept for the activity log and undo, and purged only on explicit "empty trash".

## 6. Schema (version 2)

All primary keys are UUID strings (`TEXT`) so records stay unique across devices and merge-import
works. Every table has `createdAt`, `updatedAt` (epoch ms) and, where it can be deleted, `deletedAt`.

| Table | Key columns |
|---|---|
| `account` | id, name, type (CASH/BANK/CARD/SAVINGS/OTHER), groupName, currency, openingBalanceMinor, includeInTotals, archived, sortOrder, icon, color |
| `category` | id, name, kind (INCOME/EXPENSE), parentId → category, icon, color, sortOrder |
| `person` | id, name, phone?, email?, isSelf (exactly one row true) |
| `friend_group` | id, name, type, simplifyDebts, defaultCurrency |
| `group_member` | groupId → friend_group, personId → person (PK both) |
| `txn` | id, type (INCOME/EXPENSE/TRANSFER), amountMinor, currency, date, accountId → account, toAccountId?, toAmountMinor? (cross-currency transfer), categoryId?, note, description |
| `shared_expense` | id, description, totalMinor, currency, date, groupId?, categoryId?, notes, splitType, receiptPath? |
| `expense_payer` | expenseId, personId, amountMinor, accountId? (only when the payer is the owner) |
| `expense_share` | expenseId, personId, amountMinor, weight?, percentBp?, adjustmentMinor? (the user's original input, so the edit screen can reopen it) |
| `settlement` | id, fromPersonId, toPersonId, amountMinor, currency, date, groupId?, accountId?, note |

Schema v3 (migration 2 → 3, additive only) adds `txn.receiptPath` and:

| Table | Key columns |
|---|---|
| `budget` | id, categoryId? → category (null = all spending), amountMinor, currency (monthly limit) |
| `recurring_rule` | id, templateJson (a transaction, or an expense with payers/shares), frequency, interval, startAt, endAt?, generatedCount, active |
| `bookmark` | id, name, templateJson (a transaction) |
| `expense_comment` | id, expenseId → shared_expense (CASCADE), text, createdAt |
| `activity` | id, at, summary, entityId? (local log, trimmed to 1000 rows) |

Schema v7 (migration 6 → 7, additive only) adds `captured_alert` for auto-capture: id, type,
amountMinor, currency, merchant, reference?, accountHint?, source, postedAt, status
(PENDING / ADDED / IGNORED). It holds only these parsed fields, never the alert text, and is not
part of backups. Added and ignored rows are kept 30 days so a late copy of the same payment is
still recognised. Parsing (`domain/capture/AlertParser`) and duplicate rules (`Captures`) are pure
Kotlin with unit tests; `PaymentAlertListener` (a `NotificationListenerService`) only reads
notifications of the apps listed in `PaymentApps`, and only while the user has it switched on.

Occurrence n of a recurring rule is computed from `startAt` (so monthly on the 31st clamps but does not
drift) and `generatedCount` records how many exist. Due occurrences are created in one transaction at
app start and by a daily WorkManager job. Manual exchange rates, the PIN hash and reminder settings are
small settings in SharedPreferences (`AppSettings`); the PIN is stored only as a salted PBKDF2 hash.

Constraints: FKs with `ON DELETE RESTRICT` for ledger rows (you cannot silently orphan money),
`CASCADE` from an expense or group to its own child rows, indices on every FK column and `date`.
Room cannot declare `CHECK` constraints, so positive amounts and exact payer/share sums are enforced
in the repositories and in `ExpenseValidator`.

How the combination works: there is **no** copied `txn` for a shared expense. The payer row itself
carries `accountId` when the owner paid from one of their accounts, so there is a single source of
truth. The account balance subtracts what the owner **paid**; stats count only the owner's
**share**. A settlement with `accountId` moves money in or out of that account but is never income
or spending. The Daily history merges personal transactions, shared expenses and payments.

## 7. Migration from the current v1 database

The installed app has a v1 DB (`accounts`, `categories`, `transactions`, REAL amounts). Migration
1 → 2 (`data/db/Migrations.kt`) runs inside Room's migration transaction: create the v2 tables
(statements copied from the exported schema), copy rows with new UUIDs, convert amounts with
`BigDecimal` half-up to paise, resolve categories from `categoryId` or from a "Food / groceries"
style `description`, map LOAN_GIVEN/LOAN_TAKEN to expense/income with a label, move rows that point
at a missing account to a "Recovered account", create the owner person, then drop the old tables.
Before opening Room, an untouched copy of the v1 file is kept as `expense_tracker.db.v1.bak`.

## 8. Backup / import design

```
money-backup-2026-10-21-1930.mmbackup  (ZIP, format 2)
├── manifest.json   { format: 2, schemaVersion: 3, appVersion, createdAt, deviceLabel, counts,
│                     dataSha256, encrypted, salt?, iv?, iterations, receiptCount }
└── content.zip     (or content.bin = AES-256-GCM of content.zip when a password was set)
    ├── data.json   { settings: { mainCurrency, rates }, data: { accounts: [...], ... } }
    └── receipts/<name>.jpg
```

Format 1 (first release: `manifest.json` + `data.json` in the outer ZIP) is still imported.
The password key is PBKDF2-HMAC-SHA1 (150 000 iterations, random salt); a wrong password fails the
GCM authentication check and nothing is changed.

- Written/read through the Storage Access Framework (`CreateDocument` / `OpenDocument`): no storage permission, no network.
- JSON via `kotlinx.serialization`; the Room entities are the serialized rows, including soft-deleted ones.
- Import pipeline: read → verify SHA-256 → reject newer `schemaVersion` → decode → validate (`BackupRules.validate`: references resolvable, payer and share sums equal totals, exactly one owner) → preview → safety copy of the current data to `files/backups/` (last 5 kept) → apply with `BackupDao.replaceAll` in one transaction → done, or nothing changed.
- Merge (`BackupRules.merge`): match by UUID, newer `updatedAt` wins, local wins ties (so re-importing the same file changes nothing); the two owner persons are unified; an expense's payers/shares and a group's members come from whichever side's parent won.
- Receipt photos are written to `files/receipts` before the database step (only names not already present).

## 9. Privacy

- No `INTERNET` permission.
- `allowBackup="false"` (or rules excluding the DB) so Android does not upload data to cloud backup; the explicit export is the only way data leaves the device.
- Seed data contains no real personal information; first-run asks for accounts instead.
