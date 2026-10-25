# Compatibility

What the app supports and how the numbers are worked out. The phone checklist is in [PHONE-TEST.md](PHONE-TEST.md).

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

## Phone test

The full list of what to check on a phone is in [PHONE-TEST.md](PHONE-TEST.md).
