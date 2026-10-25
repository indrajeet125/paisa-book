# Changelog

All notable changes to this project. Dates are when the change was committed.

Versions follow `MAJOR.MINOR.PATCH` (see `version.properties`).

## [3.3.0] — not released

### Added
- **Entries & views** page in More (📒):
  - Start screen: Daily, Calendar, Weekly, Monthly or Summary.
  - **Month starts on day N** (for a salary on the 25th: months run 25–24) in views, stats and
    budgets. Day 29–31 shortens in short months without drifting.
  - Week starts on Sunday or Monday (calendar grid, weekly view, weekday chart).
  - **Carry-over**: what was left from earlier months, and the balance including this month.
  - Show or hide the time and the description on the entry form.
  - **Note suggestions** from earlier entries; picking one also picks its category.
  - Subcategories on or off.
  - Start a new entry with the category instead of the number pad.
- **Income / expense colours** in Appearance: blue / red, green / red, or blue / orange
  (colour-blind friendly).
- **Amount range** in the Transactions filter (from / to; your share of a shared bill).
- **Tags** on entries ("#trip #office"): shown in the list, searchable, and a tag filter.
- **Refunds**: an income can be linked to the expense it refunds; the expense shows
  "Refunded ₹…".
- **Pay card bill**: a card account that owes money shows "Pay bill", a transfer from your bank
  account filled with the amount owed.
- **Daily average per month** chart on a category's page, to compare months of different length.
- **Second currency**: month totals also shown in a second currency, using your exchange rates.
- **Sounds** (off by default): a short tone when an entry is saved, a payment settled or a backup
  made; silent when the phone is on silent or vibrate.
- **Bill with several categories** (🧾 Items on a new entry): one bill split into lines, each with
  its own category; saved as one expense per line, same date and account, linked by a tag.
- **Itemized split bills**: an item can be quantity × price ("2x45"), and Tax %, Tip % and Discount
  fill in the extra that is shared out.
- **Split presets**: save a split (people, type and values) as "Flat 60/40" and reuse it with one
  tap; presets are included in backups.
- **Home-screen widget**: this month's spending and income and a "+" to add an entry; with the PIN
  lock on it shows no amounts.
- **Receipt review**: scan a receipt on a bill with several categories; each line waits for review
  and a category, and the total is checked against the printed one.
- **CSV import** (More → Backup → Import CSV): a bank statement or another app's export; columns are
  guessed (date, description, amount or money out / in), entries already in the app are skipped,
  and everything is checked before one all-or-nothing import. Imported entries get the tag
  "imported".
- **Warranties & loyalty cards** (More → 📜): "Warranty until" on an expense, a list of what is
  still covered, a weekly reminder 30 days before one ends; shop cards with a big number to show
  at the counter (included in backups).
- **Card spending when the bill is paid** (option): stats leave out card purchases and count each
  payment to the card as "Card bills". Entries and balances do not change.
- **Calculator** (More → 🖩): "Add as expense" opens a new entry with the result.
- **Quick add**: a quick-settings tile and a long-press shortcut on the app icon open a new entry.
- **Amount in Hindi words** while typing when the app is in Hindi ("बीस रुपये").
- **Transfer fee**: an optional fee on a new transfer is saved as an expense from the same
  account, in a "Bank charges" or "Fees" category if you have one, else "Other".

### Database
- Schema v8: `txn.tags`, `txn.refundOfId` and `txn.warrantyUntil`. Adds only; migration from v7 is tested.

## [3.2.0] — 2026-10-25

### Added
- **Auto-capture of payments** (More → 📥 Auto-capture), off until switched on:
  - Reads notifications of UPI, wallet, bank and SMS apps after the user allows notification
    access. All other apps are ignored.
  - Payments wait in a review list. **Add** opens a filled-in entry: amount, date, the name as
    the note, and the category and account last used for that name. **Ignore** has Undo.
  - Skips OTPs, offers, bills, payment requests, future and failed payments.
  - The bank SMS and the UPI app's notification for one payment are added once.
  - Paste a bank SMS, or share one to the app from the SMS app.
  - "N payments to review" banner on Transactions, a notification per payment and a daily
    reminder while some are waiting.
  - Keeps only amount, name, date, reference and the last account digits; the message itself
    is never stored or logged. Nothing leaves the phone.
- ✨ App features and Help list auto-capture.
- **Choose from contacts** when adding a friend: fills the name and number from the phone's
  contact picker. No contacts permission; only the picked contact is read.
- **Amount in words** under the amount while typing (INR, English), e.g. "One thousand two
  hundred fifty rupees", to catch an extra or missing zero.
- `docs/PHONE-TEST.md`: one checklist of everything to test on a phone (replaces the list in
  `docs/compatibility.md`).

### Fixed
- Transactions: the period, ☆, 🔍 and Filter stay on one line when the month name is long.

### Database
- Schema v7: `captured_alert` table for the review list. Adds only; migration from v6 is tested.
  Backups made by 3.2.0 cannot be restored by older versions.

## [3.1.0] — 2026-10-24

### Added
- **PIN safety**:
  - 5 free tries, then waits of 30 s, 1 min, 5 min, 15 min and 1 h. The count survives restarts,
    and setting the phone clock back does not skip a wait.
  - **Forgot PIN?** unlocks with the phone's own screen lock or fingerprint, then asks for a new
    PIN.
  - On a phone without a screen lock, the only way in is erasing the app data. The data is never
    opened without the PIN.
- **Language and look safety**:
  - 🌐 at the top of More, and the language row always reads "Language" in English too.
  - After changing language, theme, colour or text size, a "Keep?" box goes back automatically
    after 15 s.
  - "Reset display (English)" restores English and the default look.
- **Budget vs spent chart** on the Budget page:
  - A vertical bar per category or subcategory, with a dashed budget line; the part over budget
    is red.
  - Budgets can now be set on subcategories.
- **More tab as an icon grid**: 12 tiles (Settings, Appearance, Security, Categories, Repeat,
  Rates, Goals, Shopping, Reports, Backup, Privacy, Help). Each settings tile opens its own page.
- **Help & FAQ**: 10 common questions with answers, in all six languages.
- **Welcome page on first open** (new installs only): language, main currency, a first account
  and an optional PIN. Skip is always possible.
- **New friend from Lend / Borrow / Settle up**: "+ New friend" in the person picker.
- **Shopping list deadline** ("Buy by" date and time), with notifications 5 minutes before and
  when it is missed. Notifications stay quiet once everything is bought, and are set again after
  a phone restart.

### Fixed
- Stats: the period ("Oct 2026") stays on one line next to the period button.
- Ring chart: category names wrap to two lines instead of being cut ("Tra…").

### Database
- Schema v6: optional deadline on shopping lists. Adds only; migration from v5 is tested.

## [3.0.0] — 2026-10-24

### Added
- **Savings goals** (More → Planning & tools):
  - Target, optional date and icon.
  - Add or take out money, with history.
  - Amount needed per month (rounded up), plan mark on the progress bar, pace and months to go.
- **Budget groups**: Bills, Occasional costs, Debt, Savings, Fun. Set on a main category; the
  Budget page groups budgets with subtotals and shows spending per group.
- **Loans**: Lend / Borrow now saves a real loan.
  - Optional interest, per year or per month (2 % a month = 24 % a year), and a repay-by date.
  - The friend screen lists loans: overdue in red, due soon in amber, interest so far, paid back,
    amount to close, and a "Record repayment" button.
  - Repayments pay the oldest loan first, interest before principal.
- **Shopping lists**: items with quantity and price, tick off while shopping, total against an
  optional budget, bought / to-buy split.
- **"Was it worth it?"** on expenses, and a money-weighted monthly worth-it score in Trends.
- **Trends**:
  - Daily average per month with a month-end projection.
  - Average spending by weekday.
  - 12-month cash-flow table with savings rate.
- **Stats**: custom date range (Period ▾ → Custom range); the arrows move the range by its own
  length.
- **Reports** (More → Planning & tools):
  - PDF report: totals, categories with bars, cash flow, balances, every entry; page numbers.
  - Excel workbook with six formatted sheets.
  - Any period. Save to a file you pick, or share.
- **✨ App features** page (More, top right, and More → About), with "new" marks.
- **Tablets and landscape**: side rail instead of the bottom bar from 600 dp; forms and detail
  screens are centred at a readable width.
- Gradle prints each unit test as it finishes (PASSED / FAILED).
- `docs/compatibility.md`: supported devices, how the numbers are worked out, phone regression
  checklist.

- **Stats periods**: Weekly, Monthly, Quarterly, 6 months, Yearly or a custom range
  (Period ▾). Quarters and half years follow the calendar.

### Fixed
- **Duplicate categories after a merge import.** The same category made on two phones (for
  example "Rent") was added twice. Categories now match by type and name (ignoring capitals and
  spaces), and subcategories match within their parent. Entries, budgets (one per category) and
  templates point at the existing category.
- **Categories → "Combine"** cleans up duplicates already imported. Entries, budgets,
  subcategories, repeating entries and templates move to one category, in one database
  transaction.
- **Ring chart labels overlapped** when small slices sat next to each other. Labels now sit
  left and right of the ring, are pushed apart so none overlap, and have elbow leader lines.
- **Months missing from graphs.** Trends showed only 6 months and the category graph 8, so
  older entries never appeared. Both now show 12 months, and each chart says which months it
  covers.

### Changed
- All new money maths uses exact integers or BigDecimal, rounded half-up once at the end. Loan
  interest, goal plans, projections and percentages all work this way.

### Database
- Schema v5: goals, contributions, shopping lists and items, loan fields, worth
  rating, budget group. Adds only; migration from v4 is tested.

## [2.0.0] — 2026-10-23

### Added
- Versioned builds: `bumpMajor` / `bumpMinor` / `bumpPatch` tasks; APKs copied to `apk/v<version>/`.
- Charts: category donut, income vs expenses, spending pace with budget line, account balances
  over 12 months, friend balances.
- Category management with custom colours.
- Fingerprint / face unlock on top of the PIN.
- Itemized bill splits with tax/tip/discount; on-device receipt scanning.
- Database schema v4 (itemized split items).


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
