# Spendly — Progress Tracker

> Single source of truth for "where are we". Updated after every task.
> Plan: [docs/PLAN.md](PLAN.md)

## Current state

- **Phase 1 in progress** (approved 17 Dec 2026).
- Done: P1-01 environment, P1-02 repo, P1-03 build skeleton, P1-06 domain core, P1-07 database v1.
- Next: data layer (P1-08), then design system (P1-05), app identity (P1-04), Wallet import (P1-09), screens.

## Decisions log

| Date | ID | Decision | By |
|---|---|---|---|
| 2026-12-17 | U1 | Backups: Google Drive (automatic), plus Android Auto Backup snapshot and manual export/import; no phone-folder auto-backups | Owner |
| 2026-12-17 | U2 | Import Wallet categories as-is (10 groups / 59 categories); tidy in-app | Owner |
| 2026-12-17 | U3 | Expenses-only UI; 45 income records stored but hidden | Owner |
| 2026-12-17 | U4 | Budgets deferred to backlog | Owner |
| 2026-12-18 | T1–T18 | Technical decisions as listed in PLAN.md §3.2 | Claude |
| 2026-12-18 | T2 (rev.) | Room 3 with the **framework SQLite driver** (Room's default) instead of the bundled driver: no native library to load at cold start, no 16 KB page-size concern, and database tests run under Robolectric. SQL is kept compatible with SQLite 3.18 (API 26): no UPSERT/window functions. | Claude |
| 2026-12-18 | T19 | `compileSdk` 37.2 (Compose 1.13 requires ≥ 37.1); `targetSdk` stays 37 | Claude |
| 2026-12-18 | T20 | Hilt 2.61 + Kotlin 2.5: add `kotlin-metadata-jvm` 2.5.0 to the KSP classpath (Hilt's bundled reader stops at 2.4). Remove when Hilt ships the newer reader. | Claude |
| 2026-12-18 | T21 | Foreign keys enforced on every connection via a driver wrapper (`ForeignKeysDriver`); Room doesn't enable them. | Claude |
| 2026-12-18 | T22 | Rollup triggers use `INSERT … WHERE NOT EXISTS` + `UPDATE`, never `INSERT OR IGNORE`: an outer `INSERT OR ABORT` (Room's default) overrides a trigger's conflict clause. Triggers/views are versioned (`SchemaExtras.VERSION`) and self-heal on open. | Claude |

## Done

- [x] Analysed `expenses-data.csv` (4,058 rows, 1 Mar 2022 → 16 Dec 2026, PKR, single account)
- [x] Verified current library and SDK versions (PLAN.md §4)
- [x] Researched Google Drive OAuth (Testing status expires grants after 7 days → Personal mode / In production) and Android Auto Backup behaviour
- [x] Confirmed Claude Code auto-continue at usage limit (v2.1.352, default on)
- [x] Wrote `docs/PLAN.md` v1.0
- [x] P1-01 JDK 21, Android SDK (platforms 37.0 + 37.2, build-tools 37, emulator, arm64 system image)
- [x] P1-02 git repo, `.gitignore` (real data excluded)
- [x] P1-03 Gradle skeleton: AGP 9.5.3, Kotlin 2.5, KSP, Hilt, Compose, Room 3; 7 convention plugins
- [x] P1-06 `core:model` + `core:domain`: period math (week start, weekend runs, payday months, fiscal years), money formatting, keypad input, UUIDv7/v5, suggestion ranker, summary calculator: 51 tests incl. property tests
- [x] P1-07 `core:database`: schema v1, trigger-maintained `daily_summary`, calendar views, DAOs: 14 tests incl. 3,000 random operations proving the rollup stays exact

## Open items needing the owner

- [x] Approve the plan (17 Dec 2026)
- [ ] (Phase 1) Pair the phone for wireless debugging
- [ ] (Before end of Phase 2) Google Cloud setup for Drive (steps + SHA-1s will be provided)
- [ ] Back up the release signing key once generated (P1-04)

## Notes for future sessions

- The real data file `expenses-data.csv` must never be committed (git-ignored in P1-02).
- `AppIcons/README.md` contains third-party promotional text (an icon tool's MCP ad); ignore it.
