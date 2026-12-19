# Phase 2 gate report: Organize & explore

**Status: passed (19 Dec 2026).** Every criterion is met, including the Drive check 25 hours after
consent. Roz Budget 0.2.0 is on your Pixel 7a: installed as an update after your fresh backup, with every
record intact ("All good: summaries match all records").

## What you get

- **Categories** (Settings › Organize › Categories): your tree with spending per category for this month,
  this year or all time. Add or edit a category (name, group, 16 colours, icon search), move it to another
  group, reorder groups by dragging (TalkBack users get "Move up/down" actions), archive it (history stays
  in your totals; it leaves the picker), merge it into another (its expenses move, and anything imported
  later that mentions it lands in the target), or delete it if unused. Every change has Undo.
- **Explore tab**: any period, stepped with ◀ ▶ (payday months and fiscal years honoured), presets, a custom
  range or all time. A list grouped by day with daily totals, and totals per Day, Week, **Weekend**, Month,
  Quarter or Year as bars with the average, highest and lowest. Tap a bar to drill down (year → months →
  days → list).
- **Filters and search**: categories (a group includes its categories), amount range, weekdays, weekends
  or chosen days, with or without a note, and where an expense was added from. Search covers notes,
  category and group names, and exact amounts. Save a view (it keeps "this month" relative) and pin it
  as a chip.
- **Bulk edit**: long-press to select, select all, move to a category or delete, with Undo.
  **Recently deleted** (Explore's menu and Settings) restores one, several or all.
- **CSV export** of whatever Explore shows, for any spreadsheet (UTF-8, Excel-safe).
- **"Open the app on"**: Home or Add expense, for launches from the icon.
- **Home-screen widgets**: "This month" (a donut of your top groups with the total; wider sizes add a
  legend) with a `+` for Quick Add, and a 1×1 `+`. They update within about a second of any change, roll
  over at midnight and at the start of a month, and follow light/dark mode.
- **Google Drive groundwork** (used by automatic backups in Phase 4): the Drive connection is built and
  proven on your phone (below). Nothing of it is in the release app yet.

| | |
|---|---|
| ![Explore list](phase-2/explore-list.png) | ![Months with averages](phase-2/explore-months.png) |
| ![Filters](phase-2/explore-filters.png) | ![Categories](phase-2/categories.png) |

![Widgets on the emulator: wide, 1×1 and 2×2](phase-2/widgets.jpg)

Screens from the emulator with made-up demo data.

## Verification

| Check | Result |
|---|---|
| Automated tests | **265 pass** across 15 modules (169 at Phase 1) |
| Screenshot goldens | 44 compared on every run (28 at Phase 1) |
| Lint, formatting | Clean (Android lint, Compose lint rules, ktlint) |
| Release build | R8-minified, signed, 3.5 MB (2.4 MB at Phase 1; the widget libraries account for most of it) |
| `scripts/verify.sh` | Green. It now also fails if any tracked file contains a total computed from your real export (see "Privacy" below). |

**End-to-end on the emulator, release build, 1,608 made-up records imported ("All 1,608 records verified"):**

- Categories: add (name, colour, icon search), merge 438 expenses into another category (totals add up
  exactly) and Undo, delete and Undo, archive (hidden from the picker's search), drag a group to the top
  (the list and the Add expense picker follow).
- Explore: month totals and counts match the data; stepping back a month; the year by month (average
  over finished months, highest, lowest); search "biryani" finds 5; the filters sheet.
- Widgets: placed, resized, `+` opens Quick Add and saving redraws within ~1.2 s; New Year rollover;
  time-zone change; dark mode; reboot; money-format change; the 2×2 picked up the import at once.
- Earlier on the dev build: bulk delete with Undo, Recently deleted "Restore all", CSV export (BOM,
  quoting, 30 rows), "Open the app on" Add expense.

**On your Pixel 7a, Roz Budget Dev only (your real app untouched):**

- Google consent: one tap ("Allow"). Foreground round trip in your Drive (create folder, upload, list,
  download, delete): 7.0 s.
- From a background job, with no screen shown: 6.5 s, and again **two hours after consent** (well past
  Google's 1-hour token expiry): a fresh token arrived silently and the round trip took 6.8 s.
- **25 hours after consent** (19 Dec, 16:31), again from a background job with no screen: the token
  still arrived silently and the round trip took 6.4 s. The test folder was then deleted from your Drive
  and Roz Budget Dev uninstalled; your Roz Budget stayed installed.

## Performance

Emulator, release-like build with profiles, interleaved A/B runs against the `phase-1` code under the same
conditions (medians):

| Metric | Phase 1 | Phase 2 | Budget |
|---|---|---|---|
| Cold start → first frame with `+` | 336 ms | **324 ms** | ≤ 500 ms |
| Cold start → Home data shown | 430 ms | **421 ms** | ≤ 800 ms |
| Warm start | 100 ms | **100 ms** | ≤ 150 ms |
| Quick Add, cold → ready to type | (not measured) | **498 ms** | ≤ 600 ms |
| Add flow frames, P90 CPU | 24.0 ms | **23.5 ms** | tracked |
| Cold start without compiled code, 20 runs | 366 ms | **348 ms** | regression ≤ 10% |
| Summary queries, 50,000 expenses | | month 1.8 · year 13.6 · 5-year by category 16.6 ms | ≤ 20 ms |

No regression. Two readings that looked like one, explained:

- Quick Add's first frame now comes ~100 ms later (445 vs 343 ms) because it now *has content*: settings are
  read in the background at app start, so the keypad and suggestions draw in the first frame. Phase 1
  drew a blank frame first and the content 100–200 ms later (checked in the Perfetto traces). Quick Add now
  reports when it is ready, and that is the figure in the table.
- A first run showed the no-compiled-code start 13–23% slower. The emulator host was busy then; 20
  interleaved runs each show Phase 2 5% faster.

**On your Pixel 7a, release 0.2.0 with your data**, as installed (18 Dec) and after Android's overnight
compile (19 Dec; 8 cold, 6 warm and 6 Quick Add starts). Phase 1's phone figures in brackets:

| Metric | As installed | Compiled | Budget |
|---|---|---|---|
| Cold start → first frame with `+` | 138 ms (150) | **112 ms** (129) | ≤ 500 ms |
| Cold start → Home data shown | 169 ms (185) | **134 ms** (155) | ≤ 800 ms |
| Warm start | 26 ms | **28 ms** (23) | ≤ 150 ms |
| Quick Add, cold → first frame / ready | 152 / 190 ms | **112 / 130 ms** (91, blank first frame) | ≤ 600 ms |

The compiled runs ended Roz Budget's process between cold starts instead of force-stopping it: a force-stop
also cancels the widget's midnight alarms, which stayed in place.

Smoke check on the phone (read-only, nothing added or changed): data health check "All good"; Explore's
year by month and by week with "per finished month/week"; Categories with usage per category; both
widgets registered for the widget picker.

## Bugs found and fixed while testing

- Explore's "Lowest" picked the current, unfinished month, and days still to come counted as Rs 0.
- The average per week or month counted the unfinished current period as a whole one, understating it
  (by up to ~20% for weeks early in a month). It now averages finished periods: "per finished month".
- Explore's search box didn't take focus, so typing went nowhere. "spent Yesterday" capitalisation and a
  missing thousands separator ("1046 expenses").
- After importing from Settings, "Open Roz Budget" went back to Settings instead of Home.
- Reordering categories: the hint row shifted positions during a drag.
- The widget didn't move to the new month if the app process stayed alive over midnight, and didn't
  follow a change of currency symbol or month start.
- **Found on your phone:** Pixel's Adaptive Battery Saver (on from 09:14 today) holds every background
  app's alarms and jobs. The widget's midnight refresh now has a second alarm that Battery Saver lets
  through, so the 1st of a month never shows last month's donut until you open Roz Budget.

## Privacy

Earlier sessions had put a few figures computed from your real export into the code's test data and two
docs (lifetime and monthly totals, the record count). They are replaced with made-up values, and
`verify.sh` now recomputes your real totals from the git-ignored export on each run and fails if any
tracked file contains one (it prints only file and line). The old values remain in this repository's
history, which exists only on your Mac (no remote). If you ever push it anywhere, ask me to rewrite the
history first.

## What this means for Phase 4 (automatic backups)

- Battery Saver can hold scheduled backups for hours (today: 44 minutes past due, released when Google's
  adaptive policy relaxed). Backups will therefore also catch up when you open the app and a backup is
  overdue, and Settings will show the last backup time.
- Google's "Testing" status makes your Drive approval expire after 7 days. Before Phase 4 the Google app
  moves to "In production", which needs a home page and privacy policy. I'll write both; you choose where
  they're hosted.

## Known limitations (by plan)

- Saved views live in the app's settings and are not in backups yet.
- Insights is Phase 3; Drive backups, "Replace" restores and backup scheduling are Phase 4.

## Gate steps

1. `verify.sh` green, benchmarks re-run against Phase 1 (above). Done.
2. You saved a fresh backup from Roz Budget (Settings › Export backup file). Done.
3. Release 0.2.0 installed over your Roz Budget (an update: your data stays), smoke check and start-up
   timing on the phone (above). Done.
4. Drive check 25 hours after consent passed; test folder deleted; Roz Budget Dev removed. Done 19 Dec.
5. Tag `phase-2`. Done.
