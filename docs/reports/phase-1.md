# Phase 1 gate report: Foundation & fast capture

**Status:** all build, test and emulator criteria met. One step remains, on your phone: install the
release build and import your Wallet export. It needs the phone paired once (see the end of this report).

## What you get

- **Import from Wallet** with a preview (records, date range, totals, hidden income, categories, rows to
  skip) and a per-record check afterwards: on your real export, "All 4,058 records verified" and
  Rs 14,342,900 of expenses, matching Wallet to the rupee. The import can be undone; re-importing a newer
  export only adds new rows.
- **Home**: this month's total, comparison with the same days last month, per-day average, top
  categories, today and this week, expenses grouped by day. Swipe to delete with Undo; tap to edit.
- **Add expense in two taps**: `+` at the bottom right, a big keypad (with `+` to add up amounts),
  categories suggested by time of day and habit, your frequent amounts, Today/Yesterday/any date and
  time, an optional note, "Keep adding" for several in a row, and Undo after saving.
- **Quick Add** from the launcher shortcut (long-press the icon) or `spendly://add`: opens straight
  to the keypad and closes after saving.
- **Settings**: theme (light, dark, system), keypad layout, currency symbol, paisa on/off, digit
  grouping, week start, weekend days, month start day (payday months), fiscal year start, Import from
  Wallet, Export backup file, Data health check.
- **Safety net**: Android Auto Backup carries a consistent snapshot of your data (about 200 KB). After a
  reinstall or on a new phone, Spendly greets you with "Welcome back: Restore my data". You can also
  export a backup file to any app (Drive, Gmail…) at any time.
- **Midnight Lime** light and dark themes, an adaptive and themed icon, and a dev build ("Spendly Dev",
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

- Real Wallet import: preview, import and verification as above.
- Add (FAB → 450 → Taxi → Save): Home updated instantly, and Undo reverted it. Edit, delete and Undo
  all work.
- Quick Add via `spendly://add`: opens in 194 ms with the process warm, saves, and shows a toast.
- **Auto Backup round trip with `bmgr`**: backup (~197 KB, snapshot only) → uninstall → reinstall →
  "Welcome back… 4,058 records" → restore → identical totals.

**On your Pixel 7a (Android 17), dev build:**

- Welcome, Start fresh, Add (450 → Restaurants → Save) with Home updating at once and Undo offered.
- Quick Add from outside the app: opens in 147 ms with the process warm, saves, and returns to the launcher.
- The "Add expense" launcher shortcut is registered. Export opens the share sheet with the backup file,
  and the health check reports "All good".
- Fixed on the way: the dev and real builds both claimed `spendly://add`, so Android would have asked
  which one to open. The dev build now uses `spendly-dev://add`.

## Performance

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
- Undoing the only import could leave you with no categories at all.
- Import screens showed "4058" instead of "4,058", and "1 rows".
- When a restore was offered, "Import from Wallet" competed with it as a second primary button.

## Known limitations (by plan, in later phases)

- Category management, Explore (any date range, any period), search and filters, and the widget:
  Phase 2. Insights: Phase 3. Google Drive automatic backups, merge-import of backup files: Phase 4.
- Back on the Add screen discards an unsaved amount without asking. Undo snackbars last 10 seconds.
  Both are worth your feedback after a few days of use.

## Remaining for the gate (needs you once)

1. ~~Pair your phone~~ (done 18 Dec) and the on-device check of "Spendly Dev" (done). Next: install the
   release "Spendly" (with your go-ahead) and measure start-up on the phone.
2. In the release app, tap **Import from Wallet** and pick the CSV you exported from Wallet on the phone.
3. Back up the signing key (see PROGRESS.md › Open items).

Then I tag `phase-1` and start Phase 2.
