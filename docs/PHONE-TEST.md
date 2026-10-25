# Phone test

Everything to check on a real phone before a feature branch (e.g. `feature/3.3.0`) is merged
into `main`. Tick each box;
anything that fails goes into the bug log with what you did, what you expected and what happened
(no real amounts or names in screenshots).

**Version under test:** 3.3.0 (branch `feature/3.3.0`) · **APK:** `apk/v3.3.0/…-release-….apk`

Section 1 is new in 3.3.0. Section 1b is 3.2.0, which went to `main` without a phone test,
so it is checked in this round too. Sections 2–9 make sure nothing older broke.

## 0. Before you start

**Which APK:** the release APK built on the PC installs over your app and keeps the data. A
**debug APK from GitHub CI** (Actions → run → Artifacts → `debug-apk`) installs as a separate
app ("-debug" in ✨ App features) with empty data. Use it to try new features (restore a backup
into it with Merge if you want real-looking data). It cannot test step 2's update checks.

- [ ] Make a backup in the **current** app (More → Backup) and copy the file off the phone.
- [ ] Install the new APK **over** the old app. Do not uninstall first (that erases the data).
- [ ] More → ✨ App features shows the new version number.

## 1. New in 3.3.0 (test first)

### Entries & views (More → 📒)
- [ ] More shows the **📒 Entries & views** tile, and it opens a page with the options below.
- [ ] **Start screen** → Calendar. Close the app fully and open it again: Transactions opens on
  Calendar. Set it back to Daily.
- [ ] **Month starts on** → Day 25:
  - [ ] The Transactions header shows a range such as "25 Oct – 24 Nov", and ‹ › move by one
    such month.
  - [ ] An entry dated the 24th is in the earlier month; one dated the 25th is in the new one.
  - [ ] The Calendar grid starts on the 25th and ends on the 24th, with the right weekdays.
  - [ ] Stats → Monthly and the Budget page use the same 25–24 range.
  - [ ] Day 31: February ends early (27th / 28th), March starts after it, and the months do not
    drift after moving a few months forward and back.
  - [ ] Back to Day 1: everything is calendar months again.
- [ ] **Week starts on** → Monday: the calendar header starts with Mon, Weekly view weeks start
  on Monday, and the Stats → Trends weekday chart starts with Monday.
- [ ] **Carry-over** on: under the month totals, "Carried over … · Balance …". The carried amount
  equals income minus expenses of all earlier months; with a filter on, it follows the filter.
- [ ] **Show time** off: the entry form shows only the date. **Show description** off: no
  description field on new entries (an entry that already has one still shows it).
- [ ] **Suggest earlier notes** on: type the first letters of an earlier note → chips appear; tap
  one → the note is filled and, if no category was chosen yet, its category too. Off: no chips.
- [ ] **Use subcategories** off: tapping a main category picks it at once.
- [ ] **Start a new entry with the category** on: + opens the category list first, then the
  number pad. Editing an existing entry is unchanged.

### Look
- [ ] Appearance → **Income / expense colours**: Green / red and Blue / orange recolour amounts
  everywhere (lists, totals, calendar, charts, entry form) at once, and the choice survives a
  restart. Set it back to Blue / red.

### Filter and transfers
- [ ] Transactions → Filter → **Amount** from 100 to 500: only entries from ₹100 to ₹500 show (a
  shared bill counts with your share). The filter bar counts it as 1; Clear removes it.
- [ ] New **transfer** with **Fee** 20: the transfer and a separate ₹20 "Transfer fee" expense
  from the same account are saved (category "Bank charges" / "Fees" if you have one, else
  Other). Editing an existing transfer shows no fee field.

### Amount in words
- [ ] App in Hindi: typing 20 shows "बीस रुपये"; 1250.50 shows "एक हज़ार दो सौ पचास रुपये और
  पचास पैसे". In English: "Twenty rupees". Other languages: no words line.

### Tags and refunds
- [ ] New expense → **Tags** "#trip office": the list row shows "#trip #office". Search "#trip"
  finds it. Filter → Tags → trip shows only tagged entries.
- [ ] New income → **Refund of** → pick an earlier expense → save: that expense's row shows
  "Refunded ₹…". "Not a refund" clears the link.

### Bills and receipts
- [ ] New entry → **🧾 Items**: shop "Big Bazaar", lines Rice 120 → Groceries and Soap 45 →
  Household → Save: two expenses with the same date and account, both tagged "bill-…".
  A line without a category or amount is refused with a message.
- [ ] On that screen **📷 Scan receipt** (a clear printed receipt): lines are filled for review,
  tax shows as its own line, and the printed total is compared ("Matches ✓" or a warning).
- [ ] Split → itemized bill: item amount "2x45" counts as 90; Tax % 5, Tip % 10, Discount 20
  fill the extra amount, and the split adds up to the bill.
- [ ] Split → set up 60/40 between two people → **Save as preset** "Flat" → new expense →
  **⭐ Presets** → Flat: people and percentages are filled. ✕ deletes a preset. Back up and
  restore: the preset is still there.

### Cards, charts and currency
- [ ] A card account with spending shows **Pay bill ₹…** on its page → a transfer from the bank
  account, filled with the amount owed. After saving, the card balance is 0.
- [ ] Entries & views → **Count card spending when the bill is paid** on: Stats no longer shows
  card purchases in their categories but shows the bill payment as 💳 Card bills. Off: as before.
- [ ] Stats → a category → under the monthly graph, **Daily average per month** chart.
- [ ] Entries & views → **Second currency** USD with a INR → USD rate: month totals show
  "≈ $…" under them. Without a rate: a hint to add one. Off: no line.

### Quick entry and tools
- [ ] Phone quick settings → edit tiles → add **Add expense** → tap it: the app opens on a new
  entry (after the PIN if set).
- [ ] Long-press the app icon → **Add expense** shortcut opens a new entry.
- [ ] Home screen → widgets → **This month**: shows spent and income; "+" opens a new entry;
  adding an entry updates it within seconds. With the PIN on, it shows 🔒 and no amounts.
- [ ] More → **🖩 Calculator**: 120+45×2 → "Add as expense: 210" opens a new entry with 210.
- [ ] Entries & views → **Sounds** on: a short tone after saving an entry, settling up and making
  a backup; silent when the phone is on silent or vibrate. Off by default.

### Import, warranties and cards
- [ ] More → Backup → **Import CSV** with a bank statement saved as CSV: columns are guessed,
  can be changed, and the counts read "N to add · N already in the app · N unreadable".
  Import → entries appear with the tag "imported". Importing the same file again adds nothing.
- [ ] Expense → **Warranty until** a date 20 days ahead → More → **📜 Warranties & cards** lists
  it in red with days left. A past date shows "Warranty ended".
- [ ] Add a **loyalty card** (shop, number): tap it → the number in large type. Edit and delete
  work. Back up and restore: the card is still there.

## 1b. From 3.2.0 (its first phone test)

### Auto-capture
- [ ] More → 📥 **Auto-capture** → switch on: the explanation appears, then Android's
  notification access page. Allow it and come back: "Notification access allowed".
- [ ] Pay ₹1 by UPI (or receive money). Within a minute a "New payment to review" notification
  comes, and the Transactions tab shows the "payments to review" banner.
- [ ] Tap the notification: the app opens on the review list (after the PIN, if one is set).
- [ ] The bank SMS for the same payment does not add a second row.
- [ ] Tap **Add**: amount, date and name are filled in. Pick a category and save. The row leaves
  the list.
- [ ] Next payment to the same name: the category is already chosen.
- [ ] **Ignore** a row, then **Undo**: it comes back.
- [ ] An OTP SMS, a promotional SMS and a "payment failed" message add nothing.
- [ ] Long-press a bank SMS → Share → the app: "Payment added to the review list". Share a normal
  chat message: "No finished payment found".
- [ ] Paste a bank SMS into the box and tap **Read**: it is added.
- [ ] Switch it off: new payments are no longer added.
- [ ] Next day, with payments still waiting: a "payments to review" reminder comes.
- [ ] Note any bank message that was missed or read wrongly (change the numbers) so it can be
  added to the tests.

### Friends and amounts
- [ ] Split → + Add friend → 📇 **Choose from contacts**: pick someone; name and number are
  filled in and can be edited. Android asks for no contacts permission.
- [ ] Same from Lend / Borrow → + New friend and from a group's members.
- [ ] English, INR: type 20 → "Twenty rupees"; 125050 → "One lakh twenty-five thousand fifty
  rupees"; 99.50 → "Ninety-nine rupees and fifty paise". Shown on a new entry, a split expense
  and Settle up. Other languages and currencies show no words.

### Fixes
- [ ] Transactions tab with a long month name (largest text size, Tamil or Telugu): the period,
  ☆, 🔍 and Filter stay on one line.

## 2. Data and upgrade
- [ ] All earlier entries, accounts, friends, budgets, goals and shopping lists are still there.
- [ ] Back up, then restore that backup with **Merge**. Nothing is duplicated.
- [ ] Restore the backup made in step 0.
- [ ] Merge a backup from **another phone**. Same-named categories ("Rent") appear once.
- [ ] More → Categories shows "… have the same name". **Combine** leaves one, and its entries
  and budget are still there.

## 3. Entries
- [ ] Add an expense with the number pad and the 🖩 calculator (for example `120+45×2`).
- [ ] Set the time, pick a category and subcategory, and save.
- [ ] Edit, copy and delete an entry, then undo the delete.
- [ ] Answer **Was it worth it?** on an expense. Tapping the same answer again clears it.
- [ ] Do a transfer and swap the accounts with ⇅.
- [ ] Recurring entry and template: create one of each and use them.

## 4. Stats
- [ ] Income and expense pages. Tap a category for its subcategories and 8-month graph.
- [ ] Period ▾ → Weekly, Monthly, Quarterly, 6 months, Yearly and **Custom range**. The arrows
  move by one period (a custom range by its own length).
- [ ] Ring chart with small slices side by side: no label overlaps another.
- [ ] Entries in past months show on the Trends chart (12 months) and the category graph.
- [ ] Budget page: budget groups with subtotals; "Spending by budget group" adds up to 100 %.
- [ ] Budget vs spent: bars per category and subcategory, dashed budget line, red when over.
  Set a budget on a subcategory.
- [ ] Trends: daily average with month-end projection, weekday pattern, cash-flow table with
  total row, worth-it score.

## 5. Planning (More)
- [ ] **Savings goals**: create one with a target date; add money and take some out (taking out
  more than saved is refused); per-month amount, plan mark and pace line look right.
- [ ] **Shopping lists**: items with quantity and price, tick some off; total and bought /
  to-buy split are right; over budget shows red; "Remove bought items" works.
- [ ] Shopping **Buy by** a few minutes from now with items left: a notification 5 minutes
  before and one when missed. With everything ticked, nothing comes.
- [ ] Restart the phone with a deadline set: the reminder still comes.
- [ ] **Reports**: PDF and Excel for This month, This year and a custom range. Both open, totals
  match Stats, and Share works.

## 6. Split and loans
- [ ] Add a split expense with a friend and with a group; settle up.
- [ ] Lend / Borrow → **+ New friend**: the friend is created and picked.
- [ ] Lend at 2 % a month with a due date in the past: overdue in red, with interest.
- [ ] **Record repayment** for part: interest is paid first, the rest reduces the loan.
- [ ] Pay the rest: **Repaid ✓**.

## 7. More tab and first open
- [ ] More shows 16 tiles (4 per row in landscape). Each tile opens its page; ← or the back
  gesture returns to the grid.
- [ ] ❓ Help: each question opens its answer, in every language.
- [ ] Fresh install only (or after Erase app data): the welcome page asks for language,
  currency, first account and PIN. **Start** and **Skip** both work. An update never shows it.

## 8. Look, size and language
- [ ] 🌐 at the top of More opens the language list. Pick বাংলা and do nothing: after 15 s it
  goes back. Pick it again and press **Keep**: it stays.
- [ ] **Reset display (English)** returns English and the default look; data is unchanged.
- [ ] Each language: the new Auto-capture screen and ✨ App features read correctly.
- [ ] Rotate to landscape: tabs move to a side rail and nothing is cut off.
- [ ] Text size **Extra large** plus the phone's largest font: entry form, Stats, More,
  Auto-capture and the goal and loan rows still read correctly.
- [ ] Dark theme and every colour theme.

## 9. Security and privacy
- [ ] Wrong PIN 5 times: a 30 s wait with countdown; the right PIN is refused until it ends.
  Close and reopen: the wait is still there.
- [ ] **Forgot PIN?** asks for the phone lock, then a new PIN works.
- [ ] PIN and fingerprint lock still work after the update.
- [ ] Phone settings → Apps → this app → Permissions: **no internet access**.
- [ ] Phone settings → Notification access: the app is listed only if you allowed it, and
  turning it off there stops auto-capture.

## Result

| Date | Phone / Android | Result | Bugs logged |
|---|---|---|---|
| | | | |
