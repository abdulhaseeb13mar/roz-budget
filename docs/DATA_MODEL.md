# Spendly data model (as built, schema v1)

The design rationale is in [PLAN.md §5](PLAN.md). This page records what is actually in the code and the
rules every change must keep.

## Tables

| Table | Key | Purpose |
|---|---|---|
| `category` | `id` (UUID text) | Two levels: a group (`parent_id` NULL) and its categories. A group is itself pickable. `archived_at` hides it from pickers; `merged_into_id` redirects it. |
| `transactions` | `id` (UUID text) | Every expense and the hidden income rows. Soft-deleted with `deleted_at` (tombstone). |
| `daily_summary` | `local_date, category_id, type, currency` | Rollup of **active** transactions, kept exact by triggers. |
| `import_batch` | `id` | One row per import (Wallet CSV now, backup merges later) with its report JSON. Lets an import be undone. |
| `schema_extras_meta` | `key` | Version stamp for triggers and views (see below). |

Column notes:

- **Money** is `amount_minor`, a `Long` of paisa (Rs 1,250 = 125000). Always > 0; sign comes from `type`.
- **Time** is three columns: `occurred_at` (UTC epoch ms), `utc_offset_min` (offset where it happened), and
  `local_date` (epoch day of the wall-clock date there). Grouping and reports use `local_date`, so an
  expense never moves to another day when you travel or the phone's zone changes.
- **IDs**: UUIDv7 for rows created in the app (time-ordered); UUIDv5 for Wallet rows, derived from the
  row's content and its occurrence number, so re-importing the same or a newer export never duplicates.
- **Provenance**: `source` (APP, QUICK_ADD, WIDGET, SHORTCUT, WALLET_IMPORT, BACKUP) and `origin_ref`
  (the original Wallet data) are kept for analysis and the future AI layer.
- Foreign keys are **enforced** on every connection (`ForeignKeysDriver`); Room does not enable them.

## Summary layer

1. **Triggers** (`SchemaExtras`): `trg_tx_insert`, `trg_tx_update_remove_old`, `trg_tx_update_add_new`,
   `trg_tx_delete`. Update triggers fire only when a rollup column changes (amount, category, date,
   type, currency, deleted). They use `INSERT … WHERE NOT EXISTS` and then `UPDATE`, never
   `INSERT OR IGNORE`: Room's outer `INSERT OR ABORT` would override a trigger's conflict clause.
   Rows reaching `tx_count = 0` are deleted.
2. **Views** for calendar periods: `v_daily_expense`, `v_monthly_expense`, `v_quarterly_expense`,
   `v_yearly_expense`, `v_weekday_expense`, `v_expense` (active expenses with category and group).
3. **Kotlin `SummaryCalculator`** for setting-aware periods (week start, weekend days, payday months,
   fiscal years) built on `daily_summary` rows.

Self-healing: triggers and views carry `SchemaExtras.VERSION`. On every open, a missing object or a
version change drops and recreates them all. `repairExtras()` also rebuilds `daily_summary` from
`transactions`. Settings › Data health check verifies the rollup (`mismatchCount() == 0`) and repairs it.

Proof: `RollupPropertyTest` runs 3,000 random inserts, edits, deletes and restores against a
from-scratch recomputation.

## Write rules

- Every ledger write goes through `LedgerWriter` (expenses), `CategoryWriter` (categories),
  `WalletImporter`, or `LedgerSnapshots.restoreIntoEmpty` (backup). Each notifies `LedgerChangeListener`s.
- Deletes are soft. `updated_at` changes on every edit and is what backup merging (Phase 4) compares.
- Category names are unique per parent (case-insensitive) and at most 2 levels deep.

## Backup file format v1 (`*.spendly`)

A ZIP with:

- `manifest.json`: `format` = `"spendly-backup"`, `formatVersion` = 1, `schemaVersion`, `appVersion`,
  `createdAt` (ISO instant), `counts` {categories, transactions, deletedTransactions, importBatches},
  and `dataSha256`.
- `data.json`: `categories`, `transactions` (tombstones included), `importBatches`, `settings` (portable
  settings only, not device state such as onboarding). Rows are sorted by `id` and fields have a fixed
  order, so identical data gives identical bytes and `dataSha256` doubles as the content fingerprint.

Rules:

- Field names are frozen. Add optional fields; readers ignore unknown fields and unknown ZIP entries.
- Readers accept every older `formatVersion`. A newer one is refused with "Update the app".
- `BackupCodec.decode` rejects, before any write: a checksum mismatch, count mismatch, duplicate IDs,
  missing parents or categories, nesting over 2 levels, bad merges, amounts outside 1..99,999,999,999,
  and oversized entries (zip-bomb guard).
- The golden file `core/backup/src/test/resources/golden/backup-v1.spendly` must keep decoding.

## Android Auto Backup

Only `files/snapshot/` is backed up (`data_extraction_rules.xml`, `backup_rules.xml`), never the live
database or the settings file:

- `latest.spendly` is rewritten 3 s after ledger changes and checked at every app start. It is never
  written for an empty ledger.
- On a fresh install, a `latest.spendly` that Android restored is moved to `previous-install.spendly`
  before anything else can write. Welcome offers "Restore my data" from it. It is deleted only after a
  successful restore and a new snapshot.
