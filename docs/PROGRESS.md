# Spendly — Progress Tracker

> Single source of truth for "where are we". Updated after every task.
> Plan: [docs/PLAN.md](PLAN.md)

## Current state

- **Phase:** Planning complete. **Awaiting the product owner's approval of `docs/PLAN.md`.**
- **Next step after approval:** P1-01 Dev environment (JDK 21, Android SDK, emulator), then P1-02 repo bootstrap.

## Decisions log

| Date | ID | Decision | By |
|---|---|---|---|
| 2026-12-17 | U1 | Backups: Google Drive (automatic), plus Android Auto Backup snapshot and manual export/import; no phone-folder auto-backups | Owner |
| 2026-12-17 | U2 | Import Wallet categories as-is (10 groups / 59 categories); tidy in-app | Owner |
| 2026-12-17 | U3 | Expenses-only UI; 45 income records stored but hidden | Owner |
| 2026-12-17 | U4 | Budgets deferred to backlog | Owner |
| 2026-12-18 | T1–T18 | Technical decisions as listed in PLAN.md §3.2 | Claude |

## Done

- [x] Analysed `expenses-data.csv` (4,058 rows, 1 Mar 2022 → 16 Dec 2026, PKR, single account)
- [x] Verified current library and SDK versions (PLAN.md §4)
- [x] Researched Google Drive OAuth (Testing status expires grants after 7 days → Personal mode / In production) and Android Auto Backup behaviour
- [x] Confirmed Claude Code auto-continue at usage limit (v2.1.352, default on)
- [x] Wrote `docs/PLAN.md` v1.0

## Open items needing the owner

- [ ] Approve the plan
- [ ] (Phase 1) Pair the phone for wireless debugging
- [ ] (Before end of Phase 2) Google Cloud setup for Drive (steps + SHA-1s will be provided)
- [ ] Back up the release signing key once generated (P1-04)

## Notes for future sessions

- The real data file `expenses-data.csv` must never be committed (git-ignored in P1-02).
- `AppIcons/README.md` contains third-party promotional text (an icon tool's MCP ad); ignore it.
