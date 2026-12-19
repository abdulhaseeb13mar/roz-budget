# Roz Budget data model (as built, schema v1)

The design rationale is in [PLAN.md §5](PLAN.md). This page records what is actually in the code and the
rules every change must keep.

## Tables

| Table | Key | Purpose |
|---|---|---|
| `category` | `id` (UUID text) | Two levels: a group (`parent_id` NULL) and its categories. A group is itself pickable. `archived_at` hides it from pickers; `merged_into_id` redirects it. |
| `transactions` | `id` (UUID text) | Every expense and the hidden income rows. Soft-deleted with `deleted_at` (tombstone). |
| `daily_summary` | `local_date, category_id, type, currency` | Rollup of **active** transactions, kept exact by triggers. |
| `import_batch` | `id` | One row per file import with its report JSON. Nothing creates batches today; the table and the backup field stay for future imports. |
| `schema_extras_meta` | `key` | Version stamp for triggers and views (see below). |

Column notes:

- **Money** is `amount_minor`, a `Long` of paisa (Rs 1,250 = 125000). Always > 0; sign comes from `type`.
- **Time** is three columns: `occurred_at` (UTC epoch ms), `utc_offset_min` (offset where it happened), and
  `local_date` (epoch day of the wall-clock date there). Grouping and reports use `local_date`, so an
  expense never moves to another day when you travel or the phone's zone changes.
- **IDs**: UUIDv7 for rows created in the app (time-ordered). IDs never change, so backups merge by ID
  with no remapping. Starter categories have fixed IDs (`StarterCategories`), so two fresh starts line up.
- **Provenance**: `source` (APP, QUICK_ADD, WIDGET, SHORTCUT, IMPORT, BACKUP) and `origin_ref` are kept for
  analysis and the future AI layer. `IMPORT` marks history that arrived from a file.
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
  or `LedgerSnapshots` (`restoreIntoEmpty`, `merge`). Each notifies `LedgerChangeListener`s.
- Deletes are soft. `updated_at` changes on every edit and is what backup merging compares.
- Category names are unique per parent among visible categories (case and spaces ignored; merged
  and deleted ones don't count) and at most 2 levels deep, counting every row, deleted and merged
  ones included (backups reject deeper nesting).
- Category operations (`RoomCategoryWriter`), each in one transaction:
  - **Move**: a category into another group, or out as a group. A group goes inside another group
    only when it has no visible categories; its hidden rows move with it.
  - **Merge A into B**: every record of A (deleted and income included) moves to B with a fresh
    `updated_at`, and A gets `merged_into_id = B`. Group into group also moves A's categories,
    merging same-named ones. A group can't merge into its own category, nor (with categories) into
    a category.
  - **Delete**: a tombstone, only when no live expense and no merged category points at it and,
    for a group, it has no visible categories. Restoring a deleted expense brings its deleted
    category (and group) back.
  - Move, merge and delete return a `CategoryUndo` (rows before + records moved); Undo is a new
    edit and leaves records edited since alone.
- Bulk edits (`LedgerWriter.recategorize`, `deleteAll`, `restoreAll`) run in one transaction,
  in chunks of 500 ids, and notify once.

## Backup file format v1 (`*.rozbudget`)

A ZIP with:

- `manifest.json`: `format` = `"rozbudget-backup"`, `formatVersion` = 1, `schemaVersion`, `appVersion`,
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
- The golden file `core/backup/src/test/resources/golden/backup-v1.rozbudget` must keep decoding.

## Importing a backup file (Settings › Import existing Roz Budget data, or Welcome)

`BackupService.inspectFile` decodes and checks the file and writes nothing; the preview says what will
change. `importFile` re-reads the file, refuses it if its data fingerprint changed since the preview, then:

- **Roz Budget has no expenses** → `restoreIntoEmpty`: the file goes in whole, its settings applied.
- **Otherwise** → `merge` (`BackupMerge`, docs/PLAN.md §10.5), in one transaction:
  - rows match by ID; a new row is inserted; for a row on both sides the newer `updated_at` wins,
    tombstones included, so a later delete is never undone by an older file;
  - a category new to this phone but named like one of yours (same group, case and spaces ignored)
    maps onto yours; records follow merges made on this phone; categories keep their group here;
  - settings on this phone are left alone; merging the same file again changes nothing.
- Afterwards every record of the file is re-read (written ones must match the file) and the rollup is
  verified. Proven by `LedgerRoundTripTest` (idempotence, last-writer-wins both ways, tombstones,
  name mapping, merge order, rollback when the database fails halfway).

## Android Auto Backup

Only `files/snapshot/` is backed up (`data_extraction_rules.xml`, `backup_rules.xml`), never the live
database or the settings file:

- `latest.rozbudget` is rewritten 3 s after ledger changes and checked at every app start. It is never
  written for an empty ledger.
- On a fresh install, a `latest.rozbudget` that Android restored is moved to `previous-install.rozbudget`
  before anything else can write. Welcome offers "Restore my data" from it. It is deleted only after a
  successful restore and a new snapshot.
