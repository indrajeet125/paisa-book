# Play Store release checklist

Everything needed to publish the app on Google Play, in order. Nothing here changes how the app
works; it is the paperwork, the signing key and the upload file. Items marked **decide** need
the owner first.

## 1. Decisions (cannot be changed after the first upload)

| # | Decide | Why it matters | Where it goes |
|---|---|---|---|
| 1 | **App name** shown in Play (up to 30 characters), e.g. "Paisa Book" or "Hisaab" | First thing people see | `listing/*/title.txt`, `app_name` in `strings.xml` |
| 2 | **Package name** (application ID), e.g. `in.paisabook.app` | Permanent. Play rejects anything starting with `com.example` | `PLAY_APP_ID` in `version.properties` |
| 3 | **Contact email** for the listing and the privacy policy | Play requires one | `privacy-policy.html`, Play Console |

The new package name makes Play's app a **different app** from the one installed today. Move the
data once: backup in the old app → install the Play app → restore the backup.

## 2. Your own signing key (once, keep it forever)

Run in the project folder (pick a strong password and write it down somewhere safe):

```
keytool -genkeypair -v -keystore dev/keys/play-upload.keystore -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` in the project folder (git-ignored):

```
storeFile=dev/keys/play-upload.keystore
storePassword=YOUR_PASSWORD
keyAlias=upload
keyPassword=YOUR_PASSWORD
```

Copy `dev/keys/` **and the password** to a USB stick or Drive. Losing them means no more
updates. In Play Console, choose **Play App Signing** (Google keeps the final key; yours is the
upload key, which Google can reset if lost).

## 3. Build the upload file

```
./gradlew checkPlayReady bundleRelease --no-daemon
```

`checkPlayReady` stops the build if the package name still starts with `com.example` or no own
key is set. The `.aab` is copied to `apk/v<version>/` next to the APKs.

## 4. Play Console forms

| Form | Answer from |
|---|---|
| Privacy policy URL | Host `privacy-policy.html` (GitHub Pages of a public repo, or any free page) |
| Data safety | [data-safety.md](data-safety.md) |
| Notification access (auto-capture) | [permissions.md](permissions.md) |
| Store listing text, 6 languages | [listing/](listing/) |
| Screenshots | 4–8 phone screenshots with **made-up data** only |
| Content rating | Questionnaire: finance tool, no user content, no ads → "Everyone" |
| Target audience | 18+ (handles money) |
| Ads | No ads |

## 5. Testing track first

Upload to **Internal testing**, install from Play on your phone, run `docs/PHONE-TEST.md`, then
promote to Production. New personal developer accounts must run a **closed test with at least
12 testers for 14 days** before Production is allowed.
