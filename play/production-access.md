# Production access: record of the closed test and draft answers (P5-10)

Google's form has three parts: the closed test, the app, and readiness for production. This file collects the
facts during the test (22 Dec 2026 to about 5 Jan 2027) and holds the draft answers. `[…]` marks what only the
test can tell us: fill it from the log below, never with a guess. No tester names, emails or amounts here.

## Feedback log

| Date | Came through | What the tester said | What we did | Version |
|---|---|---|---|---|

"Came through" is WhatsApp, email (Send feedback in the app) or in person.

## Engagement

The app has no analytics, so usage comes from testers' own replies to the 1 January questions
(`tester-invite.md`) and from Play Console's install and Android vitals figures.

| Question | Count |
|---|---|
| Testers who replied | |
| 1. Added expenses | |
| 2. Explore | |
| 3. Insights | |
| 4. Widget | |
| 5. Google Drive backup | |
| 6. Changed categories or settings | |
| Used it most days / a few times / once | |
| Crashes and ANRs in Android vitals | |

## Draft answers

### 1. About your closed test

- **How easy was it to recruit testers?** The owner chooses what was true.
- **Tester engagement:** "[N] testers stayed opted in for the full 14 days. The app has no analytics, so I asked
  each tester what they used. [N] of the [N] who replied added expenses, [N] used Explore, [N] Insights, [N] the
  home-screen widget and [N] Google Drive backup. [Features few people tried, and why.]"
- **Did usage match production users?** "[Most logged expenses as they happened, which is how I expect people to
  use it.] Differences: [some used made-up amounts, and two weeks is too short to use the yearly views]."
- **Feedback and how it was collected:** "Through WhatsApp messages and the app's own Send feedback option, which
  opens an email to me. I sent [one reminder and one set of questions]. Testers liked [ ]. They found [ ]
  confusing and asked for [ ]."

### 2. About your app

- **Target audience:** "Adults (18 and over) who want to record their own daily spending by hand and see where it
  goes, without creating an account or linking a bank. It suits people anywhere: each user starts in their own
  currency."
- **Value:** "Roz Budget records a purchase in a few seconds, then shows spending by day, week, month or year,
  with filters, search and plain-language insights. Everything is worked out on the phone. There is no account,
  no ads and no tracking, and optional backups go to the user's own Google Drive."
- **Installs in the first year:** the owner chooses. A modest range is the honest one for a new free app with no
  advertising.

### 3. About your production readiness

- **Changes made from the closed test:** "[Each change with the feedback behind it and its version, from the log.]"
- **How you decided it was ready:** "All [N] testers' reported problems are fixed or answered. Android vitals
  shows [N] crashes and [N] ANRs over the test. Every release passes over 400 automated tests, screenshot
  comparisons, lint and a check of the final Play bundle, and the main screens pass an accessibility check. I
  also use the app for my own expenses."

## Before clicking Apply

- [ ] The Dashboard enables **Apply for production**, and 12+ testers are still opted in.
- [ ] No open crash in Android vitals; every logged problem is fixed or has an answer.
- [ ] `docs/PLAY_CONSOLE.md` answers still match the app (audience 18+, no ads, no data collected, no login).
- [ ] No `[…]` left in the answers. Click **Next** or **Apply** on each part: leaving the page loses the text.
- [ ] Keep the closed test running until Google's decision arrives by email (usually within 7 days).
