# Data safety form: answers

Play Console → App content → Data safety.

| Question | Answer | Reason |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | Nothing leaves the phone. The app has no internet permission, no server, no analytics, no ads. |
| Is all user data encrypted in transit? | Not applicable | No data is transmitted. |
| Do you provide a way for users to request that their data be deleted? | Yes | All data is on the phone: uninstalling or "Clear data" deletes it. |

"Collect" in Play's sense means sending data off the device. Data the user types in and that
stays on the phone (entries, friends, picked contacts, photos, captured payment amounts) is not
collected. Backups and reports are files the user saves or shares themself; the app does not
send them anywhere.

Keep these answers true: if a future version ever adds internet access, analytics or a crash
reporter, this form must be updated before that version is uploaded.
