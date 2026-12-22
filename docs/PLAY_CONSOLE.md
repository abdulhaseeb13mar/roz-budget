# Google Play Console: every answer for Roz Budget

What to enter in Play Console for `app.rozbudget`, in the order the Console asks, with the reason for each
answer (T82). Checked against Play Console Help on 20 Dec 2026. Store text and images live in
[`play/listing/en-US/`](../play/listing/en-US/); the setup steps are P5-07 in [PROGRESS.md](PROGRESS.md).

What the answers rest on (true of the app today; re-check them when a release changes any of it):

- No account, no servers, no ads, no analytics, no crash-reporting service, no advertising ID.
- Expenses stay in the app's private storage. They leave the phone only when the user chooses:
  - Google Drive backups, after the user taps Connect, through Google's `drive.file` permission, into the user's own Drive;
  - Android's own backup to the user's Google account;
  - the share sheet: Export backup file, Export as CSV, Share crash log, and Send feedback (an email draft).
- The fresh-install currency reads the SIM or network country on the phone (T79). It is never sent anywhere.
- Permissions: Internet, network state, notifications, run at startup, wake lock, foreground service (WorkManager,
  Android 8–11 only). There is no typed foreground-service permission and no `AD_ID`.

## Create the app

| Field | Answer |
|---|---|
| App name | `Roz Budget: Expense Tracker` |
| Package name | `app.rozbudget`: permanent, and it must match the app on the owner's phone (never the `.dev` build's) |
| Default language | English (United States) – en-US |
| App or game | App |
| Free or paid | Free (U9). Google never lets a free app become paid. |
| Declarations | Developer Program Policies, US export laws and Play App Signing terms: accept all three. |

## Protected with Play › App signing (before the first upload)

In the left menu: **Protected with Play** › expand **Play Store protection** › **Play app signing** › **Change app
signing key** (the warning about existing testers doesn't apply before any upload) › **App signing preferences**:
**Provide a copy of your app signing key**, never the preselected "Let Google manage…". Download Google's
encryption key and the PEPK tool, and tell Claude. Claude moves them to `~/Downloads/roz-pepk/` and runs PEPK in a
pseudo-terminal (it reads passwords only from a console), so no password reaches a command line (P5-02, U8). Then:

- Upload the encrypted key: `~/.rozbudget/keys/play/encrypted-app-signing-key.zip`.
- Upload the upload key's certificate: `~/.rozbudget/keys/play/upload-certificate.pem`.

Why: Play then signs with the key your phone's copy already has, so Play can update it in place, and the Drive
sign-in client (registered with that key's SHA-1) keeps working. **Do this before uploading any bundle**: once a
release uses Google's own key, the choice is permanent.

## Testing › Internal testing (first upload)

Create a release and upload `play/release/rozbudget-1.1.0-5.aab` (made by `scripts/play-bundle.sh`).
Release name `1.1.0 (5)`. Release notes: `play/listing/en-US/changelogs/5.txt`. Testers: an email list with your own
Google account. Then copy the "Join on the web" link.

## Policy › App content

| Form | Answer | Why |
|---|---|---|
| Privacy policy | `https://rozbudget.download/privacy` | Live since 19 Dec. It covers the app, Drive, Android's backup, Google Play and the currency lookup. |
| Sign-in details (was App access) | "Is any part of your app restricted?" **No** | No account or login. Google Drive is optional and uses the Google account already on the phone, through Google's consent screen, so a reviewer needs no credentials from us; it works on Play installs because Play signs with the original key (T84). |
| Ads | **No, my app does not contain ads** | U9. |
| Content rating | See [the questionnaire](#content-rating-questionnaire) | Expected result: Everyone / PEGI 3 / IARC 3+. |
| Target audience and content | Ages **18 and over** only; leave "Restrict users that Google has determined to be minors" **unticked**. "Could your store listing unintentionally appeal to children?" **No** | A money app for adults. Choosing under-18 ages would bring the Families policy requirements. Blocking minors isn't needed (rated Everyone, nothing sold) and Google's age estimates could turn away adult testers. |
| News apps | **No** | |
| Health apps | **My app does not have any health features** (or no box ticked, if that's how it is worded) | |
| Government apps | **No** | |
| Financial features | **My app doesn't provide any financial features** | Google's list is banking, loans, payments and transfers, purchase agreements, trading and funds, credit monitoring, financial advice and insurance. Recording your own spending is none of them. If a reviewer disagrees: Support services › **Other**, described as "Personal expense tracking. No money is moved, lent, invested or advised on." |
| Advertising ID | **No** | No `com.google.android.gms.permission.AD_ID` in the manifest; no ads or analytics SDKs. |
| Data safety | See [Data safety](#data-safety) | "No data collected" and "No data shared". |
| Foreground service permissions | Not expected. If asked: **Data sync**, "Finishes a Google Drive backup the user started or scheduled, on Android 8–11 only (WorkManager expedited work)." | There is no `FOREGROUND_SERVICE_*` type permission. |

### Content rating questionnaire

Email for the rating certificate: `hello@rozbudget.download`. Category: **All other app types** (utility,
productivity, reference and similar; not a game, not social).

Answer **No** to every question:

- Violence, blood, fear or horror.
- Sexuality, nudity or crude humour.
- Bad language.
- Drugs, alcohol or tobacco.
- Gambling, simulated gambling or real-money prizes.
- Users interact or exchange content with each other.
- The app shares the user's location with other users.
- The app sells digital goods.
- The app offers unrestricted internet access, such as a web browser.
- The app is a meme or user-generated-content app.

### Data safety

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| Account creation (if asked) | **My app does not allow users to create an account** |
| Data deletion (if asked) | Not applicable: no data is collected. In the app, Settings › Delete all data removes everything from the phone. |

Why "No": Google defines collection as "transmitting data from your app off a user's device". The off-device
paths are all exempt:

- **Drive backups.** Google's Data safety FAQ: if "the user chooses to upload their data directly to their own
  external drive or cloud storage account (such as Google Drive…)", the upload "is governed by the … cloud
  storage provider's terms of service and privacy policy, and your app never collects or accesses the data in
  question", then "your app does not need to declare the collection of this data". Roz Budget's backups go
  from the phone to the user's Drive, through Google's API, under Google's terms. They never reach the
  developer.
- **Android's backup** to the user's Google account. It is the same case, and it is done by Android, not by the app.
- **Exports, crash logs and feedback.** These go through the share sheet or an email draft, only when the user
  taps. This is a user-initiated transfer the user expects, which Google excludes from sharing. The developer
  receives only what the user chooses to email.
- **Currency.** The SIM country is read on the phone and used there, so it is not in scope ("only processed
  locally on the user's device").

If anything above changes, re-answer this form before releasing. That would mean an SDK that sends data, a
server, an account, or the AI assistant of Phase 6, which would send summaries to an AI provider.

## Grow › Store presence › Main store listing

| Field | Source |
|---|---|
| App name | `play/listing/en-US/title.txt` |
| Short description | `play/listing/en-US/short_description.txt` |
| Full description | `play/listing/en-US/full_description.txt` |
| App icon | `play/listing/en-US/images/icon.png` (512×512) |
| Feature graphic | `play/listing/en-US/images/featureGraphic.png` (1024×500) |
| Phone screenshots | `play/listing/en-US/images/phoneScreenshots/`, in file-name order |
| Tablet and other screenshots | none |
| AI asset declaration | **Label assets as created or edited using AI**, then tick the **icon** and the **feature graphic** only: the logo was designed with Claude. The screenshots are real captures of the app with captions and frames drawn by a script, so they are not labelled. Google leaves the call to the developer, per asset ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/17262077)). |

## Store settings

| Field | Answer |
|---|---|
| App category | **Finance** |
| Tags | Budget, Expense tracker, Personal finance (choose from Google's list; up to 5) |
| Email | `hello@rozbudget.download` (public on the store page; forwards to you, T74) |
| Phone | leave empty |
| Website | `https://rozbudget.download` |
| External marketing | leave on |

## Pricing and distribution

- **Countries:** all countries and regions (U7).
- **Devices:** leave Google's defaults. Phones and tablets are fine. Wear OS, TV and cars aren't offered, because
  the manifest has nothing for them.
- **Programs:** none.

## Account: trader status (your decision, by 1 Feb 2027)

Play Console asks every developer whether they are a **trader**: someone acting for their trade, business,
craft or profession. That status is shown to users in the EEA and the UK.

- **Trader:** Google verifies you, and your address, phone and email are shown to users there.
- **Non-trader:** users there see a notice that EU consumer law doesn't apply to your apps.

Google warns that declaring non-trader to avoid verification can get an account suspended. This is your legal
call, not a technical one. If you publish apps as a business, choose Trader. If Roz Budget is a personal,
non-commercial project (free, no ads, no purchases, U9), Non-trader fits.

## When applying for production (after the 14-day closed test)

Google asks about the closed test (recruiting, engagement, feedback and changes), the app (audience, value,
expected installs) and readiness. Claude drafts these answers from the real test record in PROGRESS.md
(P5-10) in [`play/production-access.md`](../play/production-access.md), which also holds the
feedback log. Don't use template answers: Google compares them with the test's actual activity.
