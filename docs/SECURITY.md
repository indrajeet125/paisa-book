# Security

This is a private, personal app. It has no server and no user accounts, so most security
questions are about the data stored on the phone.

## How data is protected

| Area | What the app does |
|---|---|
| Network | No `INTERNET` permission (removed even where a library asks for it). Nothing is uploaded. |
| Cloud backup | Excluded from Android cloud backup; only a user-started phone-to-phone transfer is allowed. |
| App lock | PIN stored only as a salted PBKDF2 hash; fingerprint / face handled by the Android system prompt. |
| Backups | Written only where the user chooses. Optional password: AES-256-GCM with a PBKDF2 key. |
| Receipts | Photos stay in the app's private storage. Receipt text is read on the phone. |
| Auto-capture | Off by default. Needs the user to switch it on and allow notification access in Android settings. Reads only payment, bank and SMS apps' notifications; keeps only amount, name, date, reference and last account digits, never the message; never logs it. |

## Known limits

- A forgotten PIN or backup password cannot be recovered.
- Data on a rooted or unlocked phone is readable by anyone with full access to it.
- Unencrypted backup files can be read by anyone who gets the file.

## Reporting a problem

Open a private issue or contact the owner directly. Do not attach real backup files, receipts
or screenshots with real amounts or names.
