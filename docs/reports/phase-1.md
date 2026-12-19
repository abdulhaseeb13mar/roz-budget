# Phase 1 gate report: Foundation & fast capture

**Status: passed (18 Dec 2026).** All build, test, emulator and phone criteria met. The release app is
on your Pixel 7a with all 4,058 records imported and verified.

## What you get

- **Import existing Roz Budget data** (Welcome and Settings): pick a Roz Budget backup file, see what it holds
  and what will change, then import. Into an empty Roz Budget it goes in whole; otherwise it merges with your
  data (the newer edit of a record wins, deletes stay deleted, same-named categories map onto yours, and
  importing the same file twice changes nothing). Every record is re-read and checked afterwards.
- **Your history** (4,058 records since 1 Mar 2022) was converted once into a Roz Budget backup file,
  outside the app, and cross-checked against the original by independent code: every record and all 58
  monthly totals identical, and 45 income records kept hidden.
- **Home**: this month's total, comparison with the same days last month, per-day average, top
  categories, today and this week, expenses grouped by day. Swipe to delete with Undo; tap to edit.
- **Add expense in two taps**: `+` at the bottom right, a big keypad (with `+` to add up amounts),
  categories suggested by time of day and habit, your frequent amounts, Today/Yesterday/any date and
  time, an optional note, "Keep adding" for several in a row, and Undo after saving.
- **Quick Add** from the launcher shortcut (long-press the icon) or `rozbudget://add`: opens straight
  to the keypad and closes after saving.
- **Settings**: theme (light, dark, system), keypad layout, currency symbol, paisa on/off, digit
  grouping, week start, weekend days, month start day (payday months), fiscal year start, Import
  existing Roz Budget data, Export backup file, Data health check.
- **Safety net**: Android Auto Backup carries a consistent snapshot of your data (about 200 KB). After a
  reinstall or on a new phone, Roz Budget greets you with "Welcome back: Restore my data". You can also
  export a backup file to any app (Drive, Gmail…) at any time.
- **Midnight Lime** light and dark themes, an adaptive and themed icon, and a dev build ("Roz Budget Dev",
  amber dot) that installs next to the real app for testing.

## Verification

| Check | Result |
|---|---|
| Automated tests | **169 pass** across 11 modules (2 on your real export, kept out of git) |
| Screenshot goldens | 28 compared on every run (light and dark, including 200% font size) |
| Rollup correctness | 3,000 random add/edit/delete/restore operations match a from-scratch recount |
| Backup format | Round trip through two real databases; tampered, damaged, foreign and newer-version files rejected before any write; a failed restore rolls back; golden v1 file reads |
| Lint, formatting | Clean (Android lint, Compose lint rules, ktlint) |
| Release build | R8-minified, signed, 2.4 MB, smoke-tested on the emulator (import, add, picker search, export) |
| `scripts/verify.sh` | Green. It also refuses to pass if real data is ever tracked by git. |

**End-to-end on the emulator (API 37):**

- Import of your real history (before it became a backup file): preview, import, "All 4,058 records verified".
- Add (FAB → 450 → Taxi → Save): Home updated instantly, and Undo reverted it. Edit, delete and Undo
  all work.
- Quick Add via `rozbudget://add`: opens in 194 ms with the process warm, saves, and shows a toast.
- **Auto Backup round trip with `bmgr`**: backup (~197 KB, snapshot only) → uninstall → reinstall →
  "Welcome back… 4,058 records" → restore → identical totals.

**On your Pixel 7a (Android 17), dev build:**

- Welcome, Start fresh, Add (450 → Restaurants → Save) with Home updating at once and Undo offered.
- Quick Add from outside the app: opens in 147 ms with the process warm, saves, and returns to the launcher.
- The "Add expense" launcher shortcut is registered. Export opens the share sheet with the backup file,
  and the health check reports "All good".
- Fixed on the way: the dev and real builds both claimed `rozbudget://add`, so Android would have asked
  which one to open. The dev build now uses `rozbudget-dev://add`.

## Performance

**On your Pixel 7a (Android 17), release build, your 4,058 records:**

| Metric | As installed | After Android's overnight compile | Budget |
|---|---|---|---|
| Cold start → first frame with `+` | median 150 ms | **median 129 ms** (114–159) | ≤ 500 ms |
| Cold start → Home data shown | median 185 ms | **median 155 ms** (139–185) | ≤ 800 ms |
| Warm start | | **median 23 ms** (20–29) | ≤ 150 ms |
| Quick Add, cold | | **median 91 ms** (81–100) | ≤ 600 ms |

Home on the phone matched your CSV for the months checked (December, and October against September).

Measured on the emulator with software rendering, which is slower than a real phone. Release-like build
with Baseline and Startup Profiles:

| Metric | Result (median) | Budget |
|---|---|---|
| Cold start → first frame with `+` | **324 ms** (350 ms without profile) | ≤ 500 ms |
| Cold start → Home data shown | **428 ms** | ≤ 800 ms |
| Warm start | **122 ms** | ≤ 150 ms |
| Quick Add, cold | **277 ms** | ≤ 600 ms |
| Add flow frames (CPU per frame) | P50 6.5 ms · P90 18.5 ms · P99 32.5 ms | tracked; recheck on the phone |
| Summary queries, 50,000 expenses (12× yours) | month 1.8 ms · year 13.8 ms · 5-year by category 17.2 ms · 5-year daily series 11.2 ms | ≤ 20 ms |

Saving never waits for the database: the screen closes at once and the write finishes in the
background, so it isn't cancelled if you leave.

## Bugs found and fixed while testing

- "Keep adding" reset its saved-count when you typed the next amount.
- Amounts with hidden paisa were truncated (Rs 1,250.50 showed as 1,250), so displayed totals could
  under-count. They now round half-up, and "-0" never appears.
- A 27 ms disk read on the main thread at startup, caught by StrictMode.
- Import screens showed "4058" instead of "4,058", and "1 rows".
- When a restore was offered, the import button competed with it as a second primary button.

## Known limitations (by plan, in later phases)

- Category management, Explore (any date range, any period), search and filters, and the widget:
  Phase 2. Insights: Phase 3. Google Drive automatic backups and "Replace" restores with a safety
  snapshot: Phase 4 (merge-import arrived early, in Phase 1).
- Back on the Add screen discards an unsaved amount without asking. Undo snackbars last 10 seconds.
  Both are worth your feedback after a few days of use.

## Gate steps (all done, 18 Dec)

1. Phone paired; "Roz Budget Dev" checked on it, then removed at your request.
2. Release "Roz Budget" installed; you imported your history: "All 4,058 records verified".
3. Start-up measured on the phone (above).
4. Signing key and its passwords backed up by you.

Tagged `phase-1`. Next: Phase 2 (categories, Explore, filters, widget).
