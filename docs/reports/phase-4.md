# Phase 4 gate report: Backup, restore & release

**Status: in progress (draft of 19 Dec 2026).** Everything that needs no one is done and green: automatic
Google Drive backups, restore and merge, the finished Settings, performance and accessibility passes, the
user guide, and the rename to **Roz Budget** (application ID `app.rozbudget`). Left, with you: the Android
sign-in clients for the new ID in Google Cloud, moving your data from the old app to Roz Budget on your
phone, reconnecting Drive there, and the phone measurements below marked *pending*.

## What you get

- **Google Drive backups** (Settings › Backup & restore): connect with one tap; Roz Budget sees only the
  files it creates, in a **Roz Budget Backups** folder. Backups run by themselves twice a day by default,
  from 3 times a day down to once a year; a backup with nothing changed since the last one is skipped.
  Drive keeps a thinning history: every backup of the last week, then weekly to three months, monthly to
  two years, then yearly; the newest is always kept. **Back up now**, the last and next backup, the last
  error and recent history are on the same screen. If backups fail for twice the chosen interval, or Google
  asks you to approve access again, a notification says so and opens this screen.
- **Restore and merge**: from Drive (choose a backup) or from a backup file. With data already on the phone
  you choose **Merge** (default: adds what's new, the newer edit of a record wins, importing the same file
  twice changes nothing) or **Replace**, after a preview of what the file holds. Replace first keeps a
  copy of your current data, and **Put back your data from before the last Replace** undoes it. Every
  import ends by checking each record ("All N records verified").
- **Backup files**: export one to save or send anywhere; import one on Welcome or in Settings.
- **Settings, finished**: data health check (verify, rebuild summaries), **Delete all data** (only after a
  backup you just made), crash log export, open-source licences, version.
- **Widgets** start from a still layout and redraw after writes, at midnight and, at most twice a day, on
  app start, so a lost update can no longer leave a spinner running.
- **Roz Budget** everywhere: name, icon label, widgets, notifications, backup files
  (`rozbudget-backup-….rozbudget`), the Drive folder and the website, rozbudget.download.
- `docs/USER_GUIDE.md`, written from the app's own labels and rules.

## Success criteria

| # | Criterion | Result |
|---|---|---|
| S1 | Cold start to an interactive Home on your phone, ≤ 500 ms | 112 ms first frame on 0.2.0 (Phase 2, compiled); Roz Budget 1.0: *pending* |
| S2 | Launcher → expense saved, ≤ 4 taps plus digits | Widget `+` → digits → category → Save: 3 taps; app icon → `+` → digits → category → Save: 4 |
| S3 | Import fidelity | Your full history, every record, imported and checked in Phase 1 (U5, T36); carried to Roz Budget on 20 Dec: every record verified on import, and Home, Insights and the health check identical to the old app |
| S4 | Viewing freedom | Any dates, day to year, weekends, any categories (Phase 2), plus Insights (Phase 3) |
| S5 | Backups | Drive end to end on your phone with the dev build (connect, upload, skip unchanged, restore, merge, replace, undo); first scheduled upload: *pending (20 Dec)*; Roz Budget's first Drive backup uploaded at connect (20 Dec) |
| S6 | Quality | All suites green; 0 crashes or ANRs in on-device runs; StrictMode clean (P4-06) |

## Verification

| Check | Result |
|---|---|
| Automated tests | **420 pass** across 16 modules (333 at Phase 3), plus 3 on your real data that run only on this Mac |
| Screenshot goldens | **77** compared on every run (64 at Phase 3), light and dark, some at 200% font |
| Lint, formatting | Clean (Android lint, Compose lint rules, ktlint) |
| Accessibility | Google's Accessibility Test Framework on every main screen, on the emulator: no findings |
| Merge engine | Property test: 25 random pairs of overlapping ledgers merged; nothing lost, newer edit wins, a second merge changes nothing, summaries exact |
| Drive | Mock-server tests (token retry, consent, tags); four years of twice-daily backups pruned to under 80 |
| Release build, emulator | Backup imported from Welcome and verified; Home totals equal to the old app's; every tab, Backup & restore (export, connect, back out), licences, delete screen, Quick Add; 0 crashes; launcher idle |
| Name | `verify.sh` fails if the old working name appears in any file; none inside the release APK |

## Performance

Interleaved A/B against Phase 3 on the emulator, three rounds each (Phase 3 → Roz Budget 1.0, medians per
round). Host load climbed during the run (5 → 12), so read the ranges, not single figures.

| Metric | Phase 3 | Roz Budget 1.0 | Budget |
|---|---|---|---|
| Cold start with profile, initial display | 318–353 ms | 318–398 ms | ≤ 500 ms |
| Cold start with profile, fully drawn | 399–450 ms | 397–615 ms | ≤ 800 ms |
| Quick Add cold start, initial display | 407–413 ms | 401–458 ms | tracked |
| Warm start, initial display | 92–102 ms | 102–116 ms | ≤ 150 ms |
| Add expense typing, frame CPU P50 / P90 | 6.8 / 22.5 ms | 6.9 / 21.6 ms | tracked |

Warm start came out slower in all three rounds. The code it runs is the same as Phase 3 (Home, its view
model, theme and libraries are unchanged; the shell only gained the notification hook), an earlier A/B in
Phase 4 showed no difference, and Phase 3's own report measured 111 ms for the same figure. It stays within
budget, and on your phone the warm start of 1.0 measured 31 ms. On your phone with Roz Budget: *pending*.

Release APK: 4.17 MB (3.65 MB at Phase 3: Google sign-in, OkHttp, WorkManager, the licence list).

## Bugs found and fixed while testing

- A Quick Add widget whose update was lost stayed on Glance's loading spinner for good: `+` did nothing and
  the launcher redrew 60 times a second. Widgets now start from still layouts and heal (T72).
- Redrawing the widgets on every app start kept the process alive for up to a minute, so most "cold" starts
  timed on the phone were warm. Now at most every 12 hours (T75).
- The widget clock receiver opened Glance's state file on the main thread (StrictMode); it runs in the
  background now.

## Decisions (docs/PROGRESS.md)

T62 (Replace with safety copy and undo), T63 (saved views in backups), T64–T68 (Drive folder per build,
tagged uploads, retention, token handling, schedule), T69 (Delete all data), T70 (crash log, licences),
T71 (accessibility checks), T72 and T75 (widgets), T73–T74 (website, mail, branding), T76 (rename to Roz
Budget, ID `app.rozbudget`), T77 (old backups converted once, outside the app).

## Privacy

Backups go only to your own Drive, with the `drive.file` permission: Roz Budget sees only the files it
creates. No analytics, no other network use. The conversion of your old backups runs on this Mac from a
git-ignored folder; fixtures, goldens and this report use made-up figures.

## Known limitations

- The Drive folder and files of the old app stay in your Drive; delete them when you no longer need them.
  Old backup files open in Roz Budget only after the one-time conversion (T77).
- Warm start on the emulator measured slower than Phase 3 with unchanged code (see Performance); watched,
  within budget.

## Gate steps

1. `verify.sh` green; start-up compared with Phase 3; accessibility walk; release smoke (above). Done.
2. Rename to Roz Budget, code side (P4-10). Done.
3. You add Android OAuth clients for `app.rozbudget` and `app.rozbudget.dev` in Google Cloud. Done (20 Dec).
4. First scheduled Drive upload checked on the phone. *Pending:* at 09:09 it was due on time (queued ~06:18) and
   held by Android's Doze while the phone lay unplugged; it runs at the next maintenance window or unlock.
5. Your data moved to Roz Budget on the phone: fresh backup from the old app, converted, imported,
   checked record by record; Drive connected (first backup uploaded); widgets added. Done (20 Dec).
6. Phone timings of Roz Budget. *Pending.*
7. Tag `v1.0.0`. *Pending.*
