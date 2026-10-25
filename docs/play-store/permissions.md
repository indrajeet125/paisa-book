# Permissions and what to tell Google

| Permission | Used for | If refused |
|---|---|---|
| `POST_NOTIFICATIONS` | Reminders: friends owe you, shopping deadlines, payments to review | No reminders; everything else works |
| `SCHEDULE_EXACT_ALARM` | Shopping-list "buy by" reminder on time | Reminder may come a few minutes late |
| `RECEIVE_BOOT_COMPLETED` | Set shopping reminders again after a restart | Reminders lost after a restart until the app is opened |
| `USE_BIOMETRIC` (from the library) | Optional fingerprint / face unlock | PIN only |
| Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Optional auto-capture of payments | Paste or share bank SMS instead |
| Camera / photos | Through the system picker only, for receipt photos | No receipt photos |
| Contacts | Through the system picker only, one contact at a time; **no contacts permission** | Type the name |

No `INTERNET`, no SMS permission, no location, no contacts permission.

## Notification access (auto-capture)

Notification listener access is not a "sensitive permission" form in Play Console, but Google's
policy requires a **prominent disclosure** and that the access is used only for the feature the
user turned on. The app already does this:

- Off by default; the user switches it on in More → Auto-capture.
- Before Android's access page opens, the app explains in the user's language what is read
  (payment, bank and SMS app notifications only), what is kept (amount, name, date, reference)
  and that nothing leaves the phone.
- Other apps' notifications are ignored without being read.

Text for the store description and for any review question:

> Auto-capture (optional, off by default): with your permission, the app reads notifications
> from payment, bank and SMS apps on your phone to find payments, so you can add them with one
> tap. Only the amount, name, date and reference are kept; the message is not stored and nothing
> is sent anywhere. You can turn it off at any time.
