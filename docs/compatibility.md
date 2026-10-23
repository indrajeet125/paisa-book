# Compatibility and regression checklist

What the app supports, and the checks to run on a phone before a release reaches `main`.

## Supported devices

| Item | Support |
|---|---|
| Android version | 7.0 (API 24) to 16 (API 36) |
| CPU | ARM phones (64-bit and 32-bit) in the default APK; `-Psplit` makes per-CPU APKs |
| Screen | Phones in portrait and landscape; tablets |
| Layout from 600 dp wide (tablets, most phones in landscape) | Tabs move from the bottom bar to a side rail |
| Forms and detail screens on wide screens | Centred column, at most 720 dp wide |
| Text size | App setting Small / Default / Large / Extra large, on top of the phone's font size |
| Theme | Light, dark or follow the phone; five colour themes |
| Languages | English, Hindi, Bengali, Marathi, Telugu, Tamil |
| Network | None. The app has no INTERNET permission |
| Sharing | Only when you tap Share: the chosen report goes, read-only, to the app you pick |

### Known limits

- Dates use the phone's time zone. Moving between time zones can shift an entry near midnight to
  the neighbouring day in the views. The stored time does not change.
- Interest on loans is simple interest on a 365-day year. Leap days count as ordinary days.
- Exchange rates are the ones you enter. Amounts in a currency without a rate are left out of
  totals, and a note says how many.
- PDF text uses the phone's fonts. Very old phones without fonts for a script can show boxes in
  that script.

## How the numbers are worked out

- Money is kept as whole paise (or cents) in 64-bit integers, never as floating point.
- Splits and percentages use largest-remainder allocation, so parts add up exactly. Category
  percentages always total 100.00 %.
- **Loan interest** is principal × rate × time ÷ (10 000 × 365 days). It is kept as an exact
  fraction and rounded half-up to the paisa only when shown or paid. Repayments pay the oldest
  loan first: interest, then the principal.
- **Savings goals.**
  - Needed per month is the remaining amount ÷ months left, rounded **up**, so following it
    always reaches the target.
  - The plan line is target × time passed ÷ total time.
  - Pace is saved so far ÷ months since the first deposit.
- **Insights.**
  - Daily average is the month's spending ÷ the days that have begun.
  - The month-end projection is spending × days in the month ÷ days so far, in one step (no
    rounded intermediate).
  - Savings rate is net ÷ income.
- **Worth-it score.** Worth it counts fully, okay counts half, regret counts zero, weighted by
  amount.
- **Excel dates** are exact serial numbers in local time, and amounts are exact decimals.

## Regression checklist (phone)

Install the new APK **over** the previous version. Do not uninstall it first. Then check:

### Data and upgrade
- [ ] All earlier entries, accounts, friends and budgets are still there after the update.
- [ ] Back up, then restore that backup with **Merge**. Nothing is duplicated.
- [ ] Restore a backup made with the previous version.
- [ ] Merge a backup from **another phone**. "Rent" and other same-named categories appear once.
- [ ] More → Categories shows "… have the same name". **Combine** leaves one "Rent", and its
  entries and budget are still there.

### Entries
- [ ] Add an expense with the number pad and the 🖩 calculator (for example `120+45×2`).
- [ ] Set the time, pick a category and subcategory, and save.
- [ ] Edit, copy and delete an entry, then undo the delete.
- [ ] Answer **Was it worth it?** on an expense. Tapping the same answer again clears it.
- [ ] Do a transfer and swap the accounts with ⇅.

### Stats
- [ ] Income and expense pages. Tap a category for its subcategories and 8-month graph.
- [ ] Period ▾ → Weekly, Monthly, Quarterly, 6 months, Yearly and **Custom range**. The arrows
  move by one period (a custom range by its own length).
- [ ] Ring chart with small slices side by side (for example Rent 6 % next to Transport 0 %).
  No label overlaps another.
- [ ] Add entries in several past months. They show on the Trends chart (12 months) and on the
  category graph, and each chart names its months.
- [ ] Budget page:
  - [ ] Give categories a **budget group** (More → Categories).
  - [ ] Budgets appear under group headings with subtotals.
  - [ ] "Spending by budget group" adds up to 100 %.
- [ ] Trends page:
  - [ ] Daily average, with the month-end projection for the current month.
  - [ ] Weekday pattern.
  - [ ] Cash-flow table and its total row.
  - [ ] Worth-it score.

### Planning (More → Planning & tools)
- [ ] **Savings goals.**
  - [ ] Create a goal with a target date.
  - [ ] Add money and take some out. Taking out more than was saved is refused.
  - [ ] Check the per-month amount, the plan mark on the bar and the pace line.
- [ ] **Shopping lists.**
  - [ ] Add items with a quantity and price, and tick some off.
  - [ ] The total and the bought / to-buy split are right.
  - [ ] Going over the budget shows red.
  - [ ] "Remove bought items" works.
  - [ ] Set **Buy by** to a few minutes from now, with items left. A notification comes 5 minutes
    before and again when the time is missed. Once all items are ticked, nothing comes.
  - [ ] Restart the phone with a deadline set. The reminder still comes.
- [ ] **Reports.**
  - [ ] Save a PDF and an Excel file for This month, This year and a custom range.
  - [ ] Open both. The totals match the Stats tab.
  - [ ] Share one to another app.

### More tab and first open
- [ ] More shows 12 tiles (4 per row in landscape). Each settings tile opens its page, and ← or
  the back gesture returns to the grid.
- [ ] ❓ Help: each question opens its answer, in every language.
- [ ] Fresh install only (or after Erase app data): the welcome page asks for language,
  currency, first account and PIN. **Start** creates the account; **Skip** goes straight in.
  Updating over an older version never shows it.

### Split and loans
- [ ] Lend / Borrow → "Paid by" or "Paid to" → **+ New friend**: type a name, and the friend is
  created and picked.
- [ ] Lend to a friend at 2 % a month with a due date in the past. The loan shows overdue in red,
  with interest.
- [ ] **Record repayment** for part of it. The interest is paid first and the rest reduces the
  loan.
- [ ] Pay the rest. The loan shows **Repaid ✓**.

### Look and size
- [ ] 🌐 at the top of More opens the language list. Pick বাংলা and do nothing: after 15 s it goes
  back. Pick it again and press **Keep**: it stays.
- [ ] **Reset display (English)** returns English and the default look; all data is unchanged.
- [ ] Budget page → Budget vs spent: bars per category and per subcategory, the dashed budget
  line, and a red top when over budget. Set a budget on a subcategory.
- [ ] Rotate to landscape. The tabs move to a side rail and nothing is cut off.
- [ ] Set text size **Extra large** and the phone font to its largest. Entry form, Stats, More
  and the goal and loan rows still read correctly.
- [ ] Dark theme and every colour theme.
- [ ] Each language. More → ✨ App features shows the list in that language.

### Security
- [ ] Enter a wrong PIN 5 times. A 30 s wait starts with a countdown, and the right PIN is refused
  until it ends. Close and reopen the app: the wait is still there.
- [ ] **Forgot PIN?** asks for the phone lock. After it passes, set a new PIN, and it works.
- [ ] PIN and fingerprint lock still work after the update.
- [ ] Phone settings → Apps → Permissions shows no internet access.
