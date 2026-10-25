# Features

Everything the app can do, by screen. All data stays on the phone; there is no account, no
internet permission and no cloud. To move to another phone, use a backup file.

**Legend:** ✅ built and unit-tested · 📱 not yet checked on a phone · 🧪 on its feature branch,
waiting for phone testing · ⏳ planned

## Transactions (money manager)

| Feature | Status |
|---|---|
| Income, expense and transfer between accounts, with category, note, description and date | ✅ |
| Number pad for the amount (opens when you tap the amount) | 🧪 |
| **Swap** From and To accounts in a transfer | 🧪 |
| Daily, Calendar, Weekly, Monthly and Summary views; swipe between them | 🧪 |
| Filter every view by account and category | 🧪 |
| Summary: month totals, goals, totals by account, top spending | 🧪 |
| Search by note, category, account, person or amount | ✅ 📱 |
| Templates (☆) for one-tap entry; recurring entries (daily / weekly / monthly / yearly) | ✅ 📱 |
| Receipt photo on an entry | ✅ 📱 |

## Stats

| Feature | Status |
|---|---|
| Income and expenses by category: donut, or ring with category icons | 🧪 |
| Percentage badges; tap a category to see its entries | 🧪 |
| Group by category or by note | 🧪 |
| Monthly or yearly view | ✅ 📱 |
| Budgets / goals: monthly goal for all spending and for each category | ✅ 📱 |
| Trends charts (month by month) | ✅ 📱 |

## Accounts

| Feature | Status |
|---|---|
| Cash, bank, card, savings and other accounts with opening balance and currency | ✅ 📱 |
| Balances per account and per group; archive old accounts | ✅ 📱 |

## Split (expense sharing)

| Feature | Status |
|---|---|
| Friends and groups (kept only on this phone) | ✅ 📱 |
| Split equally, by exact amounts, %, shares, adjustment or by item | ✅ 📱 |
| Several payers for one bill | ✅ 📱 |
| Balances, simplified debts, settle up | ✅ 📱 |
| Scan a receipt to fill bill items (on the phone, no internet) | ✅ 📱 |
| Comments and activity feed | ✅ 📱 |
| **Lend** and **Borrow** money with a friend | 🧪 |
| Swipe between Friends and Groups | 🧪 |

## More (settings)

| Feature | Status |
|---|---|
| Collapsible sections with a one-line summary | 🧪 |
| Language: English, Hindi, Bangla, Marathi, Telugu, Tamil | ✅ 📱 |
| Theme: System, Light, Dark · Colours: Classic, Ocean, Forest, Sunset, Berry | 🧪 |
| Text size: Small, Default, Large, Extra large | 🧪 |
| Main currency and manual exchange rates | ✅ 📱 |
| PIN lock and fingerprint / face unlock | ✅ 📱 |
| Weekly reminder of money friends owe you | ✅ 📱 |
| Categories: name, icon, colour, subcategories | ✅ 📱 |
| Backup file (optional password), restore, safety copies, CSV export | ✅ 📱 |
| Smooth sliding screen transitions | 🧪 |

## Planning & tools (new in 3.0, phone-tested ✅)

| Feature | Status |
|---|---|
| Savings goals: target, date, add / take out money, needed per month, plan mark, pace | ✅ 📱 tested |
| Budget groups (bills, occasional costs, debt, savings, fun) with subtotals and spending per group | ✅ 📱 tested |
| Loans: interest per year or per month, repay-by date, overdue in red, repayments (interest first), "Record repayment" | ✅ 📱 tested |
| Shopping lists: items, quantity, price, tick off, total vs budget | ✅ 📱 tested |
| "Was it worth it?" on expenses and a monthly worth-it score | ✅ 📱 tested |
| Trends: daily average with month-end projection, weekday pattern, 12-month cash-flow table | ✅ 📱 tested |
| Stats for any date range | ✅ 📱 tested |
| PDF report and Excel (.xlsx) workbook for any period; save or share | ✅ 📱 tested |
| ✨ App features page | ✅ 📱 tested |
| Tablets and landscape: side rail, readable width | ✅ 📱 tested |

## New in 3.1.0 (built, all unit tests pass)

| Feature | Status |
|---|---|
| PIN: 5 free tries then growing waits; **Forgot PIN?** with the phone's own lock | ✅ |
| 🌐 language safety: "Keep?" with 15 s auto-undo; Reset display (English) | ✅ |
| Budget vs spent bars by category or subcategory; budgets on subcategories | ✅ |
| More tab as an icon grid; ❓ Help & FAQ | ✅ |
| Welcome page on first open (language, currency, first account, PIN) | ✅ |
| "+ New friend" from Lend / Borrow / Settle up | ✅ |
| Shopping list deadline with reminders 5 minutes before and when missed | ✅ |

## New in 3.2.0 (built, not yet phone-tested)

| Feature | Status |
|---|---|
| **Auto-capture**: reads UPI, bank and SMS app notifications (after the user allows it) into a review list | 📱 |
| Paste a bank SMS, or share it to the app from the SMS app | 📱 |
| Review list: **Add** opens a filled-in entry (amount, date, name, last category and account for that name); **Ignore** with Undo | 📱 |
| Same payment from the bank SMS and the UPI app is added once | ✅ unit tests |
| OTPs, offers, bills, payment requests and failed payments are skipped | ✅ unit tests |
| "N payments to review" banner on Transactions, notification per payment and a daily reminder | 📱 |
| Add friend: 📇 Choose from contacts (name and number, no contacts permission) | 📱 |
| Amount in words under the amount (INR, English): "Twenty rupees" | ✅ unit tests, 📱 |

Not possible in a local-only app: bank syncing, cloud sync, sharing with other users.
Auto-capture works only from what the phone shows; it cannot fetch past bank history.
