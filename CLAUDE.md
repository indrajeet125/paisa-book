# CLAUDE.md

Guidance for Claude Code when working in this repository.

## Commands

```bash
./gradlew assembleDebug testDebugUnitTest --no-daemon   # build + all unit/Robolectric tests
./gradlew testDebugUnitTest --tests "*SplitCalculatorTest" --no-daemon   # one test class
```

The owner's PC slows down during builds: run only one Gradle process at a time, prefer
`--no-daemon`, and never start a second build while one is running.

## Rules that must not be broken

- Local-only: no backend, login, cloud sync or automatic sharing. Never add the `INTERNET`
  permission; if a library adds it, keep `tools:node="remove"` in the manifest.
- Money is integer minor units (`Long`) plus a currency code. No `Double` in money paths; use
  `domain/money/allocate` for splitting so parts add up exactly.
- Schema changes need a Room `Migration`, the exported schema in `app/schemas/`, and a
  migration test. Never use destructive migrations or delete user data.
- Domain code (`domain/`) stays pure Kotlin with unit tests; UI never touches DAOs directly.
- Every user-visible string goes in `res/values/strings.xml` and all five translations
  (`values-hi`, `-bn`, `-mr`, `-te`, `-ta`) with the same placeholders.
- Built-in names (owner "You", default categories, account groups) are stored in English and
  translated at display time (`i18n/DefaultNames.kt`).
- Never log PINs, passwords, receipt text or financial details.

## Status

Read the local `dev/STATUS.md` first (the `dev/` folder is not in git; it holds status and plans): it separates verified work
from unverified work and lists everything pending. Only mark something verified after the command
actually passed. Never commit `dev/`, backups (`*.mmbackup`), exports or signing keys.
