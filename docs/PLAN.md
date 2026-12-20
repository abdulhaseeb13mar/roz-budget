# Roz Budget — Development Plan

**Version** 1.1 · 20 Dec 2026 · **Status:** Phases 1–4 done (v1.0.0); Phase 5 awaiting your approval
**Product owner:** you · **Lead engineer & tester:** Claude

---

## 0. Executive summary

Roz Budget is a native Android expense tracker built around two promises:

1. **Capture in seconds.** Open → tap `+` (bottom-right) → type the amount → tap a suggested category → Save. A typical entry is 4 taps plus the digits.
2. **See your spending any way you want.** Any date range, totals by day / week / weekend / month / quarter / year, your own categories, and real insights.

| | |
|---|---|
| **Stack** | Kotlin 2.5 · Jetpack Compose (Material 3) · Room 3 on bundled SQLite · Hilt · Navigation 3 · WorkManager · Glance (widget) · Vico (charts) · Google Drive REST (backups) |
| **Your decisions** | Google Drive backups, plus Android Auto Backup and manual export · Wallet categories imported as-is · expenses-only UI (45 income records kept but hidden) · no budgets for now |
| **Phase 1** | **Foundation & fast capture.** Project setup and the Midnight Lime theme. Database with the summary layer. Wallet import of all 4,058 records, verified to the rupee. Home, Add/Edit, launcher shortcut, startup tuning, and an on-device backup safety net. |
| **Phase 2** | **Organize & explore.** Category management (create, edit, archive, merge, move). Explore with any date range and period totals. Filters, saved views, bulk edit, and the home-screen widget. |
| **Phase 3** | **Insights.** Analytics dashboard, charts, comparisons, spending patterns, and rule-based insight cards. |
| **Phase 4** | **Backup, restore & release.** Automatic Drive backups (3×/day to 1×/year, default 2×/day). Restore and merge-import. Settings, performance hardening, v1.0, and cutover from Wallet. |
| **Phase 5** | **Google Play release** (added 20 Dec 2026). Each user's own currency, a Play bundle signed with your existing key, store listing and policy answers, a 14-day closed test, then production in every country. |
| **Phase 6 (later)** | AI assistant using your own API key. Not built now, but its data foundations are laid from day 1. |
| **Your time** | Pair your phone once, a ~10-minute Google Cloud setup, two consent taps, and the cutover. I do everything else, including testing on your phone. |

Phases run back-to-back without waiting on you. Each ends with a written report, screenshots and an updated build on your phone.

---

## 1. Goals, non-goals, success criteria

**Goals:** fast capture · complete freedom over how you view your data · your own category structure · actionable insight · your data stays safe (automatic backups, merge-import) · a codebase built to grow (AI next).

**Not in v1:**
- an income UI
- budgets
- multiple currencies or accounts
- sync between devices
- iOS
- Play Store publishing (now Phase 5, §12)
- the AI assistant (Phase 6)

| # | Success criterion (checked at the Phase 4 gate) | Target |
|---|---|---|
| S1 | Cold start to an interactive Home with the `+` button on your phone | ≤ 500 ms TTID, re-calibrated once I measure your device in Phase 1 |
| S2 | Launcher → expense saved | ≤ 4 taps plus digits for a typical entry |
| S3 | Import fidelity | 4,058 of 4,058 records; totals per year, month and category equal the CSV exactly |
| S4 | Viewing freedom | any start/end date; totals per day, week, weekend, month, quarter and year; any category subset |
| S5 | Backups | automatic Drive backup at the chosen frequency; restore and merge verified end-to-end |
| S6 | Quality | every automated suite green; zero crashes or ANRs in on-device runs; StrictMode clean |

---

## 2. What your Wallet data tells us

`expenses-data.csv`: 4,058 rows, semicolon-separated, 19 columns.

| Finding | Detail | Design consequence |
|---|---|---|
| **Volume** | 4,058 records: 4,013 expenses and 45 income. About 1,000 a year recently. | Tiny for SQLite: every query runs in milliseconds, even after 20 years. |
| **Range** | 1 Mar 2022 → 16 Dec 2026, about 4.8 years, not 7. | If Wallet holds older data, re-export with the full date range. Re-import never creates duplicates. |
| **Currency / account** | 100% PKR, one account ("Cash"), whole rupees only. | Single-currency UI. Amounts stored in paisa, shown as whole rupees. |
| **Unused fields** | Note, payee, labels, GPS and transfers are never used. | Add screen = amount + category (+ date). The note is optional and collapsed. |
| **Category concentration** | 59 categories in 10 Wallet groups. The top 8 cover 53% of entries; the top 10 cover 61%. | 8 smart suggestion chips cover most entries. |
| **Repeated amounts** | 46.5% of entries reuse a category+amount pair seen at least 3 times. Examples: Fuel Rs 500 (66×), Parking Rs 30 (31×), Office lunch Rs 40 (32×). | "Frequent amounts" chips appear once a category is picked: a one-tap amount. |
| **When you log** | About 90% of entries are logged between noon and 2 am, including 413 between midnight and 3 am. | One-tap "Yesterday" chip. |
| **Batch logging** | 26% of entries come within 10 minutes of the previous one, up to 18 a day. | "Keep adding" mode: the screen stays open and the chosen date sticks. |
| **Big tickets** | Up to Rs 216,700 in one entry. Rs 14.34 M in total. | Keypad and formatting handle up to 999,999,999. Charts use compact formats (1.2M). |
| **Wallet quirks** | 'food delivery' is a custom child of envelope 1002. The 'Income' group holds 2 expense categories (Pocket money, Tani support income). 2 income rows sit in expense categories. Group-level entries exist, e.g. 'Food & Drinks' (225). | The importer handles each case explicitly (§9). |
| **Possible duplicates** | 5 pairs share category and amount within the same minute. | Imported as-is. A duplicate finder is in the backlog. |

Spending by year (expenses only): 2022 Rs 0.58 M (Mar–Dec) · 2023 Rs 1.42 M · 2024 Rs 4.28 M · 2025 Rs 4.59 M · 2026 Rs 3.47 M (to 16 Dec). These numbers become golden test values (§11.4).

---

## 3. Decisions

### 3.1 Your decisions (17 Dec 2026)

| # | Topic | Decision |
|---|---|---|
| U1 | Backups | **Google Drive** (automatic, visible "Roz Budget Backups" folder). Also included: Android Auto Backup safety net, manual "export backup file" (share sheet), and import from file. No phone-folder auto-backups. |
| U2 | Categories | Import Wallet's 10 groups and 59 categories **as-is**; tidy up inside Roz Budget afterwards. Each record keeps its original Wallet category name. |
| U3 | Income | **Expenses-only UI.** The 45 income records are stored but excluded from every view. |
| U4 | Budgets | **Not in this plan** (backlog). |
| — | From your brief | Backup frequency 3×/day … 1×/year, default 2×/day. `+` at bottom-right. Light/dark themes. Midnight Lime palette. Widget = month pie + `+`. Summaries maintained from day 1. AI as a separate later phase. |

### 3.2 Technical decisions

| # | Decision | Why | Rejected |
|---|---|---|---|
| T1 | **Native Android: Kotlin + Jetpack Compose** | Fastest cold start (no JS/Dart runtime to boot); first-class widgets, WorkManager and SQLite; best tooling | Flutter (engine start-up cost; widgets need native code anyway) · React Native (slower start-up) · XML Views (slower to build; Compose + Baseline Profiles is fast) |
| T2 | **SQLite via Room 3.0 + framework SQLite driver** *(revised 18 Dec, see PROGRESS.md)* | Period analytics are GROUP BY queries, which SQLite does in-process in milliseconds. Room 3 (stable since Jul 2026) is Google's current, Kotlin-first version. The bundled driver gives a modern SQLite (UPSERT, window functions, JSON) on every Android version, and the same engine runs in JVM tests. **Fallback:** Room 2.8.5 (same API shape), decided in the day-1 spike. | Realm (deprecated) · ObjectBox (weak aggregation) · raw SQLite (no compile-checked queries) |
| T3 | **Summary layer:** trigger-maintained daily rollup + SQL views + Summary Engine (§6.3) | Meets "keep summarized data from day 1" in a way that cannot drift: SQLite updates the rollup in the same transaction as every insert, edit, delete, import or merge. Week, weekend, month, quarter, year and custom periods derive from it in milliseconds, so new summary types instantly cover all history. | Storing many separate period tables (drift risk; week and weekend definitions depend on your settings) |
| T4 | **UUID primary keys.** UUIDv7 for new rows; deterministic name-based UUIDs for Wallet rows. | Merge-import needs no ID remapping. Re-importing a Wallet CSV can never duplicate. | Auto-increment integers |
| T5 | **Soft deletes** (tombstones) + `updated_at` on every row | Correct merges (a deleted expense doesn't come back from an older backup), Undo, Recently deleted | Hard deletes |
| T6 | **Money = Long minor units** (paisa) + ISO currency code per row | Exact arithmetic; leaves room for multi-currency | Double/BigDecimal columns |
| T7 | **Time = UTC instant + UTC offset at entry + derived local date** | "Tuesday 9 pm in Lahore" stays Tuesday even if you travel; all period math runs on local dates | Local-time strings only |
| T8 | **Hilt** dependency injection | Compile-time-checked wiring (fewer runtime surprises while I work autonomously); standard ViewModel/WorkManager integration | Koin (runtime resolution) · manual DI (boilerplate grows) |
| T9 | **Navigation 3** (1.2, stable) | Compose-native back stack as plain state; easy deep links for the widget and shortcut | Navigation-Compose 2.x |
| T10 | **Vico 3.4** for line/column/pie + **custom Canvas** for donut, calendar heatmap and sparklines. The widget donut is drawn to a bitmap. | Compose-first, maintained, themeable. Custom Canvas where full control matters. | MPAndroidChart (View-based, unmaintained) |
| T11 | **Jetpack Glance 1.2** for the widget | Compose-style API on top of RemoteViews | Hand-written RemoteViews |
| T12 | **DataStore (Preferences)** for settings | Async, transactional, tiny | SharedPreferences |
| T13 | **Backups:** versioned JSON-in-ZIP. Google Drive with `drive.file` scope via Google Identity `AuthorizationClient` + Drive REST v3 on OkHttp. Auto Backup carries a consistent snapshot file, not the live database. | Small, inspectable, forward-compatible. No heavy Google client libraries. Snapshot avoids WAL inconsistency. | Raw DB file copies · `drive.appdata` (hidden from you) |
| T14 | **Two app identities:** `app.rozbudget.dev` ("Roz Budget Dev") and `app.rozbudget` ("Roz Budget"), installed side by side | I test on your phone without ever touching your real data | One identity |
| T15 | **Multi-module Gradle** (~20 modules, convention plugins) | Enforced layering, faster incremental builds, isolated features (AI = new module) | Single module |
| T16 | **minSdk 26** (Android 8), **target/compile 37** (Android 17) | Covers essentially all active phones; java.time built in | — |
| T17 | **Quality tooling:** Spotless + ktlint (+ Compose rules), Android Lint (+ Slack Compose checks), Kover coverage | Consistent style; catches Compose pitfalls | Detekt (its Kotlin-2 release is still alpha) |
| T18 | **No analytics or crash SDKs**; crashes logged locally and exportable | Privacy and start-up time | Firebase Crashlytics |

---

## 4. Tech stack (pinned, verified on 17 Dec 2026)

| Area | Library | Version |
|---|---|---|
| Build | Gradle · Android Gradle Plugin · JDK | 9.9.4 · 9.5.3 · 21 (Temurin/OpenJDK) |
| Language | Kotlin · KSP · Coroutines · Serialization · Immutable collections | 2.5.0 · 2.3.16 · 1.11.0 · 1.13.0 · 0.5.2 |
| UI | Compose BOM · Material 3 · Activity Compose · Lifecycle | 2026.12.00 · 1.5.0 · 1.13.0 · 2.11.1 |
| Navigation | Navigation 3 · lifecycle-viewmodel-navigation3 | 1.2.2 · 2.11.1 |
| Data | Room 3 (+ paging, testing) · sqlite-bundled · DataStore · Paging | 3.0.3 · 2.7.1 · 1.3.0 · 3.5.3 |
| DI | Hilt · androidx.hilt | 2.61 · 1.4.0 |
| Background | WorkManager | 2.12.0 |
| Widget | Glance appwidget (+ testing) | 1.2.0 |
| Charts | Vico (compose-m3) | 3.4.0 |
| Start-up | core-splashscreen · profileinstaller · Baseline Profile plugin · Macrobenchmark | 1.2.0 · 1.4.1 · 1.5.0 · 1.5.0 |
| Backups | play-services-auth (AuthorizationClient) · OkHttp (+ MockWebServer) | 22.0.0 · 5.5.1 |
| Testing | JUnit 4 · AndroidX Test · Robolectric · Roborazzi · Turbine · Truth · Kotest-property · MockK · Kover | 4.13.2 · runner 1.7.0 · 4.18.1 · 1.82.0 · 1.2.1 · 1.4.5 · 6.2.7 · 1.14.13 · 0.9.11 |
| Style | Spotless · ktlint Compose rules · Slack compose-lint-checks | 8.12.0 · 0.7.0 · 1.6.1 |
| SDK | platform · build-tools · emulator image | android-37 · 37.0.0 · `android-37.0` arm64 (ATD + Google APIs, plus a 16 KB-page image) |

Versions live in `gradle/libs.versions.toml`. I upgrade deliberately, never mid-phase.

---

## 5. Architecture

### 5.1 Layers and data flow

```
 Compose screen ──events──▶ ViewModel ──▶ Domain (use cases, Summary Engine API, period math: pure Kotlin)
      ▲                        │                         │
      └──── StateFlow<UiState>─┘                         ▼
                                   Data (repositories, Wallet importer, backup engine)
                                      │               │                │
                                   Room 3        DataStore      Drive REST / files
```

- **Unidirectional data flow:** immutable `UiState`; one-off effects go through a channel.
- **Single write path:** every write goes through `LedgerWriter`, which validates, stamps time and IDs, then signals the widget and backup. No other code writes the ledger tables.
- **Reads are Flows:** a database change updates every screen and the widget automatically.
- **Injected `Clock` and dispatchers**, so all time logic is deterministic in tests.
- **No disk or network work on the main thread.** StrictMode is enforced in dev builds.

### 5.2 Modules

| Module | Type | Contents |
|---|---|---|
| `build-logic/convention` | Gradle | Convention plugins: android-application, android-library, compose, hilt, room, jvm-library, testing |
| `app` | Android app | `RozBudgetApp`, `MainActivity`, `QuickAddActivity`, Nav3 graph, deep links, shortcuts, DI root |
| `core/model` | Kotlin/JVM | Domain types: `Money`, `Transaction`, `Category`, `DateRange`, `Granularity`, `PeriodConfig`, `SpendFilter` |
| `core/domain` | Kotlin/JVM | Use cases, Summary Engine interfaces, period math, suggestion ranking, insight rules, retention policy, ID generators, `Clock` |
| `core/database` | Android lib | Room 3 database, entities, DAOs, views, trigger installer, migrations, exported schemas |
| `core/datastore` | Android lib | Settings (DataStore) |
| `core/data` | Android lib | Repository implementations, `LedgerWriter`, Summary Engine SQL implementation, Wallet CSV importer |
| `core/backup` | Android lib | Backup format reader/writer, merge and restore engine, scheduler worker, `BackupTransport` interface, Auto Backup snapshot |
| `sync/gdrive` | Android lib | Google Drive transport (auth + REST). Isolated: the app works fully without it. |
| `core/designsystem` | Android lib | Midnight Lime theme, typography, tokens, base components, chart components |
| `core/ui` | Android lib | Model-aware UI pieces: AmountText, CategoryIcon, TransactionRow, PeriodSwitcher, Keypad |
| `core/testing` | Android lib | Fakes, test-data builders, rules, shared fixtures |
| `feature/home` · `feature/entry` · `feature/explore` · `feature/insights` · `feature/categories` · `feature/settings` · `feature/onboarding` | Android libs | One per screen family |
| `widget` | Android lib | Glance widgets and bitmap donut renderer |
| `benchmark` | Android test | Macrobenchmarks and Baseline Profile generator |

Dependency rule: `feature/*` → `core/domain`, `core/model`, `core/ui`, `core/designsystem`. `core/data` → `core/domain`, `core/database`, `core/datastore`. `app` wires everything. Features never touch the database directly.

### 5.3 Build variants and identities

| Variant | Application ID | Name / icon | Purpose |
|---|---|---|---|
| `debug` | `app.rozbudget.dev` | "Roz Budget Dev", amber-badged icon | My development and on-device testing. Safe to wipe. |
| `release` | `app.rozbudget` | "Roz Budget" | **Your real app.** R8 full mode, signed with the release key. |
| `benchmark` | `app.rozbudget` (release-like) | — | Performance measurement only (emulator, or your phone with care) |

The release keystore lives outside the repo (`~/.rozbudget/keys/`), with passwords in `~/.gradle/gradle.properties`. **You must back it up:** losing it means future updates can't install over your app.

---

## 6. Data model (schema v1)

### 6.1 Principles

- **IDs:** UUID text keys everywhere. New rows use UUIDv7 (time-ordered). Wallet rows use name-based UUIDs derived from the row content, so the same row always maps to the same ID.
- **Metadata:** every row carries `created_at`, `updated_at` and `deleted_at` (epoch ms). Deletes are soft. Reads go through "active" queries that exclude tombstones.
- **Provenance:** `source` records where a row came from (app, quick-add, widget, shortcut, Wallet import, backup) and `origin_ref` keeps the original Wallet data. This is irreplaceable for later analysis and AI; it costs nothing at capture time.
- **Expenses-only (U3):** transactions keep a `type` column. The UI and every summary query use `type = 'EXPENSE'` only.

### 6.2 Tables

```sql
category (
  id              TEXT PRIMARY KEY,      -- UUID
  parent_id       TEXT NULL  REFERENCES category(id),   -- max 2 levels (group → category)
  name            TEXT NOT NULL,         -- unique per parent (case-insensitive), enforced in domain
  icon_key        TEXT NOT NULL,         -- Material Symbols name, e.g. "local_gas_station"
  color_key       TEXT NOT NULL,         -- palette token with light/dark variants, e.g. "cat_orange"
  sort_order      INTEGER NOT NULL,
  archived_at     INTEGER NULL,          -- hidden from pickers; history and analytics kept
  merged_into_id  TEXT NULL REFERENCES category(id),    -- set when merged; importer follows it
  origin          TEXT NOT NULL,         -- USER | WALLET_IMPORT
  origin_ref      TEXT NULL,             -- e.g. "wallet:1002:food delivery"
  created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER NULL
)

transactions (
  id              TEXT PRIMARY KEY,      -- UUIDv7, or name-based UUID for Wallet rows
  type            TEXT NOT NULL,         -- EXPENSE | INCOME (income hidden, U3)
  amount_minor    INTEGER NOT NULL,      -- > 0, paisa (Rs 1,250 = 125000)
  currency        TEXT NOT NULL,         -- ISO 4217, 'PKR'
  category_id     TEXT NOT NULL REFERENCES category(id),
  occurred_at     INTEGER NOT NULL,      -- epoch ms, UTC instant
  utc_offset_min  INTEGER NOT NULL,      -- offset in effect when it happened (PKT = +300)
  local_date      INTEGER NOT NULL,      -- epoch day of the local date (derived, indexed)
  note            TEXT NULL,
  source          TEXT NOT NULL,         -- APP | QUICK_ADD | WIDGET | SHORTCUT | WALLET_IMPORT | BACKUP
  import_batch_id TEXT NULL REFERENCES import_batch(id),
  origin_ref      TEXT NULL,             -- Wallet: original category | envelope | raw-row hash
  created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, deleted_at INTEGER NULL
)
  INDEX (local_date) · INDEX (category_id, local_date) · INDEX (updated_at)

daily_summary (                          -- rollup, maintained by triggers (§6.3)
  local_date INTEGER, category_id TEXT, type TEXT, currency TEXT,
  total_minor INTEGER NOT NULL, tx_count INTEGER NOT NULL,
  PRIMARY KEY (local_date, category_id, type, currency)
)

import_batch (                           -- audit trail and "undo import"
  id TEXT PRIMARY KEY, source TEXT,      -- WALLET_CSV | BACKUP_MERGE | BACKUP_RESTORE
  file_name TEXT, file_sha256 TEXT, started_at INTEGER, finished_at INTEGER,
  rows_read INTEGER, inserted INTEGER, updated INTEGER, skipped INTEGER, failed INTEGER,
  status TEXT, report_json TEXT
)
```

Every column and its meaning is documented in `docs/DATA_MODEL.md`, written in Phase 1. That file later becomes part of the AI assistant's schema briefing.

### 6.3 The summary layer: "summaries from day 1"

```
transactions ──(SQLite triggers, same transaction)──▶ daily_summary   (date × category, always exact)
                                                         │
                     SQL views (calendar-based)  ◀───────┤  v_monthly · v_quarterly · v_yearly · v_weekday
                                                         │
          Summary Engine (Kotlin, setting-aware) ◀───────┘  week · weekend · month · quarter · year · custom ranges,
                                                             your week start, weekend days, month start day, fiscal year
```

**1. Rollup.** `daily_summary` is updated by three SQLite triggers (insert, update, delete) using UPSERT. They handle edits correctly: an edit subtracts the old values and adds the new ones. This covers soft delete, restore, and changes to amount, category or date. Because the database itself maintains the rollup inside the same transaction, no code path can leave it stale: not the importer, a merge, or a bulk edit. A `rebuildSummaries()` routine and a "data health" check recompute everything from raw rows and compare. Both are used in tests and from Settings.

**2. Views.** Calendar-based monthly, quarterly, yearly and weekday views give the future AI a clean SQL vocabulary.

**3. Summary Engine** (domain API, used by Home, Explore, Insights, the widget, and later the AI):

- `totals(range, filter)` → sum, count, average per day, average per expense, largest
- `series(range, granularity, filter)` → zero-filled buckets for DAY / WEEK / **WEEKEND** / MONTH / QUARTER / YEAR
- `byCategory(range, filter, level)` → group-level or category-level shares
- `matrix(range, granularity, filter, level)` → period × category; feeds stacked charts, year-over-year tables and the AI digest
- `byWeekday`, `weekendSplit`, `byHour`, `calendar`, `top(n)`, `compare(rangeA, rangeB)`

It reads the rollup for date, category and weekday filters, and raw rows for text or amount filters. A property-based test proves both paths agree.

**Why this layout:** your data is small, so every summary computes in milliseconds and any new summary type is instantly available for all 7 years. The one materialized table is kept exact by the database itself.

### 6.4 Settings (DataStore) and defaults

| Key | Default | Phase |
|---|---|---|
| Theme | System (Light / Dark selectable) | 1 |
| Currency · symbol · decimals · digit grouping | PKR · "Rs" · off · 1,250,000 (lakh style 12,50,000 optional) | 1 / 4 |
| Week starts on · weekend days | Monday · Saturday + Sunday | 1 |
| Month start day · year start month | 1 · January (e.g. 25 for payday cycles, July for fiscal years) | 2 |
| Open app on | Home (or straight to Add expense) | 2 |
| Keypad layout | Phone (1-2-3 on top) or Calculator (7-8-9 on top) | 1 |
| Backup frequency | Twice daily | 4 |
| Drive account · folder id · last success · last fingerprint | — | 4 |

### 6.5 Migrations

- Room schema JSON is exported and committed. Every schema change ships a migration and a migration test.
- Trigger SQL is reinstalled idempotently at the end of every migration.
- A destructive migration fallback is **never** enabled in release builds.

---

## 7. UX specification

### 7.1 Navigation map

```
Launcher icon ─▶ MainActivity: [ Home | Explore | Insights ]   (bottom navigation; gear icon → Settings)
                     │  `+` FAB at bottom-right on all three tabs (same spot every time)
                     ├─▶ Add / Edit expense (full screen)
                     ├─▶ Category detail · Period drill-down · Compare
                     └─▶ Settings ─▶ Categories · Backup & restore · Import from Wallet · Preferences · About
Long-press icon "Add expense" ─┐
Widget `+` ────────────────────┴─▶ QuickAddActivity (Add screen only; Save returns you to where you were)
Deep link: rozbudget://add
```

### 7.2 Home

```
┌──────────────────────────────────────┐
│ Roz Budget                           ⚙  │
│ ◀ December 2026 ▶                    │
│ Rs 154,320                           │  big tabular number
│ ▲ 12% vs Nov · Rs 9,645/day          │  red when up, green when down
│ ███████▆▆▅▅▄▃▂  top categories bar    │  tap → Insights
│ Today Rs 800 · This week Rs 12,400   │
├──────────────────────────────────────┤
│ Today                         Rs 800 │
│   🍲 Home food                Rs 660 │  tap → edit · swipe → delete (undo)
│   💊 Pharmacy                 Rs 140 │
│ Yesterday                   Rs 5,000 │
│   🤲 Charity                Rs 5,000 │
│   … last 30 days, "See all" → Explore│
│                               ( + )  │  FAB 16 dp above the nav bar, right edge
├──────────────────────────────────────┤
│   Home        Explore       Insights │
└──────────────────────────────────────┘
```

The FAB is visible and tappable on the very first frame; it does not wait for data. Home data appears within the start-up budget (§8).

### 7.3 Add / Edit expense: the most important screen

```
┌──────────────────────────────────────┐
│ ✕   Add expense            ⟳ Keep adding │
│                                      │
│               Rs 1,250               │  live amount (shows "450 + 800" while summing)
│   (Today) (Yesterday) (📅 Pick)  9:41 pm │  date chips · tap time to change
│   ✎ Add note                         │  collapsed
├──────────────────────────────────────┤
│ Suggested                     All ▸  │  "All" = searchable picker with groups
│ [Home food] [Restaurants] [Fuel]     │  8 smart chips, ranked for this time and day
│ [Taxi] [Office lunch] [Parking] …    │
│ Frequent: [Rs 500] [Rs 300] [Rs 1,000] │  appears after a category is picked
├──────────────────────────────────────┤
│    1      2      3      ⌫            │
│    4      5      6      +            │  "+" sums items (e.g. 450 + 120)
│    7      8      9    ┌──────┐       │
│    00     0      ·    │ SAVE │       │  biggest target, bottom-right, lime
└───────────────────────┴──────┴───────┘
```

**Behaviour:**

- **Opening:** the custom keypad is active immediately. There is no system keyboard and no animation wait.
- **Order:** amount and category can be entered in either order. Save is enabled once amount > 0 and a category is chosen.
- **Smart suggestions** (pure domain function, unit-tested) rank categories by:
  - frequency in the last 90 days,
  - frequency within ±2 hours of now on the same day type (weekday or weekend) over 180 days,
  - recency.

  With your history these are accurate from the first launch.
- **Frequent amounts:** the top 3 amounts for the selected category in the last 90 days. One tap fills the amount, so "Parking Rs 30" is `+` → Parking → Rs 30 → Save.
- **Date:**
  - It defaults to now.
  - "Yesterday" is one tap, and the time is kept.
  - A future date is allowed but labelled.
  - In Keep-adding mode the chosen date persists between entries.
- **Keep adding:** after Save, the amount and category clear, and the date stays. A snackbar shows "Saved Rs 660 · Home food · Undo" with a running count.
- **Edit mode:** the same screen, pre-filled, plus Delete (with Undo).
- **Robustness:**
  - The draft survives rotation and process death (SavedStateHandle).
  - Haptic tick on key press.
  - Every key has a TalkBack label.
  - The layout holds at 200% font scale.

### 7.4 Explore (Phase 2): complete freedom over the data

```
┌──────────────────────────────────────┐
│ Explore                     🔍   ⋮   │
│ ◀  December 2026  ▶      [Filters ·2]│  ◀ ▶ steps by the current period length
│ This month · Last month · This year · All time · Custom… │
│ Rs 154,320 · 92 expenses · Rs 9,645/day                  │
│ View: [List] Day Week Weekend Month Quarter Year         │
├──────────────────────────────────────┤
│ List view: expenses grouped by day with daily totals    │
│ Period view (e.g. Month):                                │
│   Dec 2026 ██████████████▌ Rs 154,320                    │
│   Nov 2026 ███████████     Rs 121,800   tap → drill into │
│   Avg Rs 131,400 · highest Oct · lowest Jun              │
│                                ( + ) │
└──────────────────────────────────────┘
```

- **Range:** any custom range (any start, any end), plus presets: today, yesterday, this/last week, this/last month, this/last quarter, this/last year, last 7/30/90/365 days, year-to-date, all time.
- **Filters:**
  - categories (tree multi-select; picking a group includes its children)
  - amount min/max
  - days (weekdays, weekends, or specific weekdays)
  - text search (note, category name)
  - has note
  - source
- **Saved views:** name a filter + period + view combination (e.g. "Food, monthly, weekends only") and pin it to the top of Explore.
- **Bulk edit:** long-press to multi-select, then recategorize or delete (with Undo). Useful for tidying imported Wallet data.
- **CSV export:** of whatever is currently filtered.

### 7.5 Insights (Phase 3)

Cards stacked vertically, sharing the period control with Explore:

1. **Overview:**
   - the period total
   - change vs the previous period and vs the same period last year
   - average per day
   - projected month-end (current month)
   - number of expenses
2. **Spending pace:** a cumulative line for this month vs last month vs your 6-month average.
3. **Categories:** donut plus a ranked list with share %, change vs the previous period and a sparkline. Group or category level. Tap → category detail.
4. **Trend:** columns by week / month / quarter / year, optionally stacked by the top 5 categories, with a rolling-average line.
5. **Patterns:**
   - average per weekday
   - weekend vs weekday split
   - hour of day
   - calendar heatmap of daily spend
   - no-spend days
6. **Insight cards** (rule-based, each linking to its evidence). Examples:
   - "Food delivery +45% vs your 6-month average"
   - "Weekends were 38% of this month's spend"
   - "Unusual: Rs 48,000 in Electronics, 4.1× your typical large expense"
   - "Online subscriptions look recurring: about Rs 4,200/month"
7. **Top expenses** of the period.

Further screens:

- **Category detail:**
  - trend
  - subcategory split
  - average ticket
  - frequency
  - share
  - transactions
- **Compare:** two arbitrary periods side by side, with a per-category diff.
- **Year-over-year matrix:** month × year heat table.

### 7.6 Categories (Phase 2)

- **Tree view:** groups with their categories, each showing the expense count and total for a chosen period.
- **Create / edit:**
  - name
  - icon (searchable curated Material Symbols set)
  - colour (palette swatches; light and dark variants are automatic)
  - parent
- **Organize:**
  - Reorder by drag.
  - **Archive / unarchive:** archived categories are hidden from pickers; their history stays in analytics.
  - **Move** a category to another group.
  - **Merge A into B:** all of A's expenses move to B, and A is retired with a pointer so future Wallet re-imports map to B.
- **Delete:** only when unused. Otherwise the app suggests archive or merge.
- **Rules:** 2 levels maximum; names unique within a group; Undo for every destructive action.

### 7.7 Settings

| Section | Contents |
|---|---|
| **Appearance** | Theme (System / Light / Dark), open-app-on |
| **Preferences** | Currency symbol, decimals, digit grouping, week start, weekend days, month start day, fiscal year start, keypad layout |
| **Categories** | Opens category management |
| **Backup & restore** | Google Drive connection, automatic backup frequency, Back up now, status and history, Restore from Drive, Import backup file (merge or replace), Export backup file (share) |
| **Data** | Import from Wallet CSV, Recently deleted, Data health check, Export CSV, Delete all data (makes a backup first) |
| **About** | Version, licences, local crash log export |

### 7.8 Widget (Phase 2)

```
 2×2                                4×2
┌────────────────┐   ┌──────────────────────────────────┐
│ December       │   │ December             Rs 154,320  │
│   ◔ donut      │   │  ◔ donut   ● Charity      32 %   │
│   Rs 154K      │   │            ● Rent         21 %   │
│            (+) │   │            ● Food & Drinks 12 % (+)│
└────────────────┘   └──────────────────────────────────┘
```

- **Content:** the donut shows the top 5 categories plus "Other" for the current month. It's drawn to a bitmap, so it renders crisply on every launcher.
- **Taps:** `+` opens QuickAddActivity directly. Tapping anywhere else opens Home.
- **Updates:**
  - within about a second of any add, edit or delete
  - at midnight and on month rollover (WorkManager)
  - on time-zone change and on reboot
- **Theming:** follows system light/dark.
- **Bonus:** a 1×1 "quick add" widget that is just the `+`.

### 7.9 Onboarding and Wallet import (Phase 1)

- **First launch:** choose "Import from Wallet" or "Start fresh".
- **Pick file:** use the system file picker.
- **Preview:**
  - the file and the time zone the times will be read in
  - rows found
  - date range
  - expenses and their total
  - income records that will be stored but hidden
  - the category tree to be created
  - warnings, and rows already present (on re-import)
- **Import:** one atomic transaction (under a second for 4k rows). A verification step then recomputes per-month totals from the database and compares them with the file: "✓ All 4,058 records verified".
- **Re-runnable:** the same flow runs later from Settings → Import from Wallet, which is how the cutover works.

### 7.10 Midnight Lime theme

Your palette maps onto Material 3 roles (full table in Appendix B). One accessibility adjustment is needed.

**The problem:** lime `#A3E635` on white has a contrast of only **1.5:1**, unreadable as text or thin lines.

**The fix in light mode:**
- Lime is used as a **fill**: the FAB, the Save button, selected chips and chart accents, always with dark text `#0F172A` on top (11.8:1).
- Text and outline accents use a darker lime derived from the palette, `#4D7C0F` (5.0:1).

**Dark mode** needs no change: `#B9F34A` on `#0B0F0C` is 14.7:1.

An automated test asserts WCAG AA for every foreground/background pair. Amounts are shown in neutral text colour (red everywhere would be noise in an expenses-only app). Red and green are reserved for changes vs a previous period.

### 7.11 Iconography, type and motion

- **Icons:** a curated Material Symbols Rounded set of about 150 icons, generated as vector drawables so the widget can use them too.
- **Launcher icon:** built from `rozbudget.svg`:
  - adaptive (background `#0B0F0C`, lime foreground)
  - monochrome layer for Android 13+ themed icons
  - the dev variant gets an amber badge
- **Type:** system sans-serif (no font loading at start-up), with tabular figures for every amount.
- **Motion:** short and purposeful; nothing ever blocks input.

---

## 8. Performance plan: fast and snappy

| Metric | Budget (calibrated on your phone in P1-15) | How it's measured |
|---|---|---|
| Cold start → first frame with `+` (TTID) | ≤ 500 ms | Macrobenchmark `StartupTimingMetric` on the release-like benchmark build |
| Cold start → Home data shown (TTFD) | ≤ 800 ms | `reportFullyDrawn` + Macrobenchmark |
| Warm start | ≤ 150 ms | Macrobenchmark |
| Tap `+` → keypad interactive | ≤ 150 ms | Macrobenchmark custom trace |
| Widget `+` → Add screen (cold) | ≤ 600 ms | Macrobenchmark |
| Save → back on Home | ≤ 100 ms (optimistic UI, async write) | UI test + trace |
| Explore and Insights scrolling | P95 frame < 16 ms, no janky frames | `FrameTimingMetric` |
| Any summary query on 5 years of data | ≤ 20 ms | JVM performance test on a 50k-row synthetic DB |

**Techniques:**
- Nothing heavy in `Application.onCreate`: WorkManager is initialized on demand and there are no third-party SDKs.
- The database opens off the main thread in parallel with the first frame.
- Baseline and Startup Profiles are generated and shipped (profileinstaller).
- R8 full mode in release.
- Stable, immutable UI models, so Compose skips work.
- A system splash screen with no artificial delay.
- StrictMode in dev builds.
- Perfetto traces whenever a budget is missed.

**Regression rule:** each phase gate re-runs the benchmarks. A regression over 10% blocks the gate.

---

## 9. Wallet import specification

**Parsing:**
- Semicolon-delimited, quotes and escaped quotes supported.
- Tolerates a UTF-8 BOM and CRLF line endings.
- Columns are mapped by header name, so column order doesn't matter and extra columns are ignored.
- Invalid rows are reported, never silently dropped.

**Row rules:**

| Case | Handling |
|---|---|
| `type=Expenses`, PKR, amount < 0 | Imported as EXPENSE, `amount_minor = −amount × 100` |
| `type=Income` (45 rows) | Imported as INCOME, hidden from all views (U3) |
| `transfer=true`, zero amount, non-PKR currency, bad date | Skipped and listed in the report (none exist in your file) |
| Date `yyyy-MM-dd HH:mm:ss` | Read as local time in the phone's time zone (shown in the preview, e.g. Asia/Karachi +05:00); offset stored per row |
| Category whose name equals its group's name (e.g. 'Food & Drinks', env 1003) | Attached to the **group** itself; Roz Budget lets you log directly against a group |
| `custom_category=true` ('food delivery') | Child of the group its envelope belongs to (Food & Drinks) |
| Envelope group = `envelope_id ÷ 1000` | 1 Food & Drinks · 2 Shopping · 3 Housing · 4 Transportation · 5 Vehicle · 6 Life & Entertainment · 7 Communication, PC · 8 Financial expenses · 9 Investments · 10 Income · unknown → "Other" |

**Deterministic IDs:**
- **Transaction:** `UUIDv5(ns, "wallet|date|amount|category|envelope|note|occurrence#")`. The occurrence number separates genuinely identical rows.
- **Category:** `UUIDv5(ns, "wallet-cat|envelope|name")`.
- **Group:** `UUIDv5(ns, "wallet-group|n")`.

**Re-import and cutover:**
- Rows already present are skipped, so importing a newer full export adds only what's new.
- Categories resolve through `origin_ref` and the `merged_into_id` chain, so your renames and merges inside Roz Budget are respected.
- Every import is an `import_batch` that can be undone as a unit.

**Result:** 10 groups and 50 categories are created (60 entries; the full mapping with icons is in Appendix A). Each record keeps its original Wallet category name in `origin_ref`.

---

## 10. Backup & restore specification

### 10.1 Backup file format v1

`rozbudget-backup-2026-12-18T0930.rozbudget` is a ZIP containing:

- `manifest.json`: format name and version, database schema version, app version, created at, record counts, SHA-256 of `data.json`, and a content fingerprint
- `data.json`: categories, transactions (including tombstones) and portable settings, sorted by ID so identical data produces identical bytes

Readers keep accepting every older format version. Golden backup files committed to the repo prove it. A corrupt file or checksum mismatch is rejected before anything changes. 5 years of data is roughly 100–300 KB.

### 10.2 Destinations

| Destination | Mechanism | Phase |
|---|---|---|
| **Google Drive (automatic)** | `drive.file` scope: a visible **"Roz Budget Backups"** folder in your Drive; the app can see only files it created. Auth via Google Identity `AuthorizationClient` (play-services-auth 22): one consent tap, then silent tokens in background workers. Upload via Drive REST v3 multipart (OkHttp). Free; no quota concerns at this size. | Spike P2, done P4 |
| **Android Auto Backup** (safety net) | The backup job also writes a consistent snapshot file (same format) into app storage; Auto Backup rules include only that snapshot and settings, **not** the live DB, avoiding WAL inconsistency. Android backs it up to your Google account about once a day (idle + Wi-Fi, ≤ 25 MB) and restores it automatically when the app is installed on a new phone. Roz Budget then offers "Restore n records from device backup". | P1 |
| **Export backup file** | Writes a `.rozbudget` file to the share sheet (email, Telegram, Drive, …) | P1 |
| **Import backup file** | System file picker → preview → Merge or Replace | P4 |

### 10.3 Google OAuth setup (once, by you; I'll send exact steps with your SHA-1 values)

**Fact found while planning:** an OAuth app left in Google's **Testing** status loses its authorization **after 7 days**, which would silently break automatic backups.

**Primary setup:**
1. Use Google's **Personal mode** at `console.cloud.google.com/auth/overview/personal`. It is meant for single-user apps: no verification, no "unverified app" screen, no 7-day expiry. Use the same Google account you'll back up to.
2. Create one **Android** OAuth client per app identity: `app.rozbudget` with the release SHA-1, and `app.rozbudget.dev` with the debug SHA-1.
3. Enable the **Google Drive API**.

**Fallback:** if Personal mode misbehaves with `AuthorizationClient` (not yet documented either way, hence the P2 spike), use an External app moved to **In production**. `drive.file` is a non-sensitive scope, so no verification is needed.

**Last resort:** keep Testing status and have Roz Budget prompt for a quick re-consent each week.

### 10.4 Automatic backup schedule

| Frequency option | Interval |
|---|---|
| 3× a day (maximum) | 8 h |
| **2× a day (default)** | **12 h** |
| Daily | 24 h |
| Every 3 days · Weekly · Every 2 weeks | 3 d · 7 d · 14 d |
| Monthly · Quarterly · Every 6 months | 1 · 3 · 6 months |
| Yearly (minimum) | 12 months |

- **Scheduling:** a WorkManager periodic job runs with the chosen interval. Its constraints are "network connected" and "battery not low". It is persisted across reboots and retries with exponential backoff. An `isDue(lastSuccess, frequency, now)` gate makes frequency changes and clock changes behave correctly.
- **Skip unchanged:** if the content fingerprint equals the last uploaded one, the upload is skipped and "checked, no changes" is recorded.
- **Retention on Drive:** keep everything from the last 7 days, then 1 per week for 3 months, 1 per month for 2 years, and 1 per year forever. That stays under ~50 MB even after decades.
- **Failure alerts:**
  - A notification fires if backups have failed for longer than 2× the interval, or if Google needs you to sign in again.
  - Notification permission is requested only when you enable backups.
- **Status in Settings:** last successful backup, next due time, last error, and backup history.

### 10.5 Merge and restore semantics

- **Merge (import into existing data):**
  - **Rows:** matched by ID. A new row is inserted. For an existing row, the one with the newer `updated_at` wins, tombstones included.
  - **Category name collisions** (same group, same name, different ID): the incoming category is mapped onto yours.
  - **Atomicity:** everything runs in one transaction, and the triggers keep summaries exact.
  - **Report:** inserted, updated, unchanged and skipped counts.
- **Replace (restore):** before any change, Roz Budget writes a safety snapshot of your current data, then replaces everything atomically. The restore itself can be undone from that snapshot.
- **Properties proven by tests:**
  - Merging the same backup twice changes nothing.
  - Nothing you have is lost unless a newer edit or delete supersedes it.
  - The order of merges doesn't matter for non-conflicting data.

---

## 11. Testing strategy (tester hat on)

### 11.1 Test pyramid

| Layer | Tools | Runs on | Covers |
|---|---|---|---|
| Unit (pure Kotlin) | JUnit 4, Truth, Kotest-property, Turbine | JVM | Money parsing/formatting, period math, suggestion ranking, insight rules, retention, `isDue`, merge rules, CSV parsing |
| Database | Room 3 + bundled SQLite (identical engine to device) | JVM | DAOs, views, triggers (property-based), migrations, constraints, query plans use indexes |
| ViewModel | Turbine + fakes | JVM | Add flow state machine, filter state, import wizard |
| Compose UI | Compose UI Test on Robolectric | JVM | Keypad, Save enablement, pickers, filters, category dialogs, accessibility semantics |
| Screenshot | Roborazzi | JVM | Every screen × light/dark × font scale 1.0/1.5 × narrow/wide; golden images in repo |
| Instrumented | AndroidX Test + Gradle Managed Device (API 37 ATD, arm64) | Emulator | End-to-end flows, WorkManager, widget, Auto Backup via `bmgr`, 16 KB page-size image |
| On-device | adb, UI Automator, screencap, logcat | Your phone (dev build) | Smoke checklist, real performance, OEM quirks |
| Performance | Macrobenchmark | Emulator + your phone | Start-up, add flow, scroll jank; Baseline Profile generation |
| Real-data golden | Expected values computed independently in Python from your CSV | JVM (local only, never committed) | Totals per year, month and category; counts; date range |

**Coverage:** ≥ 85% line coverage on `core/*` (Kover); every user flow has at least one UI test and one end-to-end test.

**Bug rule:** every bug I find gets a failing regression test first, then the fix.

### 11.2 Scenario catalogue (excerpt; the full list grows with each feature)

**Add expense:**
- Empty, zero or overflow amounts keep Save disabled.
- Leading zeros, backspace and `450+120=570` work.
- A negative sum is rejected; `.` is hidden unless decimals are on.
- The date flows work: Today, Yesterday, a past date, and a labelled future date.
- Local date is correct at 23:59:59 and 00:00:00.
- Keep-adding persists the date.
- Undo restores the exact previous state.
- Rotation and process death restore the draft.
- TalkBack labels are present, and 200% font scale doesn't break the layout.

**Wallet import:**
- BOM, CRLF, quoted `;`, missing and reordered columns, and an empty or header-only file are all handled.
- Rows that are transfers, zero-amount, non-PKR or malformed are reported.
- Group-level and custom categories land in the right place, and unknown envelopes go to "Other".
- Re-importing the same file adds 0 rows; a newer file adds only the delta.
- Re-import respects renames and merges done in the app.
- A failure halfway leaves nothing behind (atomic).
- 50k rows import in under 5 s.

**Summary triggers:**
- Random sequences of insert, edit, soft delete, restore, hard delete, category change, date change and merge always leave `daily_summary` equal to a from-scratch GROUP BY (property-based, thousands of cases).

**Period math:**
- Week start Monday/Sunday/Saturday; weekends Sat–Sun, Fri–Sat and Sun only.
- Month start days 1, 15, 25 and 31 (in February that means the last day); fiscal year starting in July.
- Quarter, year and leap-day boundaries.
- DST zones and travel offsets.
- "Last 7 days" is inclusive.

**Backup and merge:**
- Round-trip; older-format golden files still read.
- Corrupt or tampered files are rejected without changes.
- Merge is idempotent; last-writer-wins and tombstones are respected; name collisions are mapped.
- An interrupted restore rolls back.

**Drive:**
- Against a mock server: the folder is created once, uploads, lists, retention deletes.
- A 401 triggers clear-token and one retry; a 403 or 429 triggers backoff.
- Offline runs retry later; an auth resolution shows a notification; unchanged data is skipped.

**Widget:**
- Renders correctly with zero, one, and more than 5 categories ("Other").
- Month rollover and light/dark both work.
- `+` opens QuickAdd, and the widget refreshes within about 1 s of a change.

### 11.3 Definition of Done

**Per task:**
- Code and tests are written; all module tests pass.
- Spotless, lint and the build are clean with no new warnings.
- Screenshots are updated if the UI changed.
- Docs are updated (PROGRESS.md, DATA_MODEL.md when the schema changes).
- The change is committed.

**Per phase gate:**
- `scripts/verify.sh` is green: everything above plus coverage, the release build, and screenshot verification.
- The instrumented suite is green on the emulator.
- The on-device smoke checklist passes on your phone.
- Performance budgets hold.
- `docs/reports/phase-N.md` is written with metrics and screenshots.
- The release build is installed on your phone and the phase is tagged in git.

### 11.4 Data privacy in tests

Your real CSV and any expectations derived from it stay **local and git-ignored**. Committed tests use synthetic fixtures with the same shape and quirks.

---

## 12. Phases

### Phase 1 — Foundation & fast capture

**At the end you can:** install Roz Budget, import all your Wallet history (verified), and add, edit and delete expenses in seconds from the app, the launcher shortcut or `rozbudget://add`. Light/dark Midnight Lime theme. Data protected by Android Auto Backup.

- **P1-01 Dev environment.**
  - Homebrew OpenJDK 21.
  - Android command-line tools → `~/Library/Android/sdk`.
  - Packages: platform-tools, platform 37, build-tools 37.0.0, emulator, and arm64 system images (Android 17 ATD + Google APIs, plus a 16 KB-page image).
  - Accept SDK licences.
  - `scripts/env.sh` sets the environment without touching your dotfiles.
  - **Done when:** `java`, `adb` and `sdkmanager` work, and a headless emulator boots.
- **P1-02 Repo bootstrap.**
  - `git init`.
  - `.gitignore`: build outputs, `local.properties`, keystores, `expenses-data.csv` and real-data fixtures.
  - `README.md`, `CLAUDE.md` (conventions and commands for every future session), `docs/PROGRESS.md`.
  - Your `AppIcons/` and `rozbudget.svg` are kept as source assets.
- **P1-03 Gradle skeleton & quality tooling.**
  - Gradle 9.9.4 wrapper, version catalog, `build-logic` convention plugins, all modules.
  - Spotless/ktlint, Lint + Compose checks, Kover, test dependencies.
  - Configuration cache on.
  - `scripts/verify.sh`.
  - **Done when:** `./gradlew build` and `verify.sh` pass.
  - **Spike first:** Room 3 + KSP + AGP 9.5 + Kotlin 2.5 compile together. If not, fall back to Room 2.8.5 and record the decision.
- **P1-04 App identity.**
  - Variants (dev / release / benchmark).
  - Release and debug keystores, plus their SHA-1 values for the Google setup.
  - Adaptive and monochrome launcher icon from `rozbudget.svg`; legacy mipmaps from your PNGs; amber-badged dev icon.
  - SplashScreen API with themed background.
- **P1-05 Design system.**
  - Midnight Lime colour schemes (Appendix B), extended semantic colours, typography with tabular figures, shape and spacing tokens.
  - Components: top bar, FAB, primary button, AmountText, CategoryIcon, chips, cards, keypad, period switcher, empty state, skeleton.
  - Every component gets Roborazzi golden screenshots in light and dark.
  - Automated contrast test.
- **P1-06 Domain core.**
  - `Money` (paisa, formatting `Rs 1,250` and compact `1.2M`, keypad expression parsing).
  - `DateRange`, presets, stepping, `PeriodConfig` (week start, weekend days, month start day, fiscal year), bucketing for every granularity including WEEKEND.
  - UUIDv7 and v5 generators; `Clock`.
  - Exhaustive tests (§11.2).
- **P1-07 Database v1 + summary layer.**
  - Room 3 + bundled driver.
  - Entities, DAOs, views, trigger installer, exported schema, migration test harness.
  - Property-based trigger tests; query-plan and performance tests on 50k synthetic rows.
  - `docs/DATA_MODEL.md`.
- **P1-08 Data layer.**
  - Repositories and `LedgerWriter`.
  - Settings repository.
  - Summary Engine v1: totals, series, by category, today/week/month.
  - Suggestion engine (categories + frequent amounts).
  - Tests with fakes and real DB.
- **P1-09 Wallet importer + onboarding.**
  - Parser, validator, mapper with icons and colours (Appendix A), deterministic IDs.
  - Preview, atomic import, verification report, undo-import.
  - First-run onboarding.
  - Synthetic fixture tests plus local real-data golden test: 4,058 records, per-month and per-category totals equal.
- **P1-10 App shell.**
  - `MainActivity` + Navigation 3.
  - Bottom navigation (Explore and Insights show "coming in Phase 2/3" until built).
  - `QuickAddActivity`, launcher shortcut "Add expense", `rozbudget://add`.
  - Edge-to-edge, predictive back.
- **P1-11 Home** (§7.2), with month stepping, the stacked category bar, recent days and the empty state.
- **P1-12 Add/Edit expense** (§7.3), including:
  - smart and frequent chips
  - the full category picker with search
  - date and time chips and pickers
  - note
  - Keep adding
  - edit and delete with Undo
  - process-death safety
  - haptics
- **P1-13 Settings v1.**
  - Theme, currency symbol, week start, weekend days, keypad layout.
  - Import from Wallet, About.
- **P1-14 Data safety net.**
  - Backup format v1 writer/reader, with restore into an empty install.
  - Auto Backup snapshot and rules.
  - "Restore from device backup" prompt on a fresh install.
  - Export backup file (share).
  - `bmgr` backup/restore test on the emulator.
- **P1-15 Performance baseline.**
  - Benchmark module: cold/warm start, add flow.
  - Baseline and Startup Profile generation.
  - Measure on the emulator and your phone; calibrate the §8 budgets.
- **P1-16 Phase 1 gate.**
  - Full suites green.
  - On-device E2E with the dev build.
  - Release build installed on your phone with your Wallet data imported.
  - `docs/reports/phase-1.md`; tag `phase-1`.

### Phase 2 — Organize & explore

**At the end you can:**
- reorganize categories freely
- view any date range with totals by day, week, weekend, month, quarter or year
- filter and search, save your favourite views, and bulk-fix old entries
- use the home-screen widget

- **P2-01 Drive de-risk spike** (needs your Google setup + 1 consent tap on the dev app).
  - Authorize, upload, list and delete in the "Roz Budget Backups" folder.
  - Confirm a silent token works from a background worker 24 h+ later.
  - Lock in Personal mode or switch to the fallback (§10.3).
- **P2-02 Category management** (§7.6): CRUD, icon and colour pickers, reorder, archive, move, merge (with `merged_into_id`), delete-if-unused, Undo.
- **P2-03 Explore: list & periods** (§7.4).
  - Any custom range, presets, ◀ ▶ stepping.
  - Paged list grouped by day with daily totals.
  - Summary strip.
- **P2-04 Period totals:** Day / Week / **Weekend** / Month / Quarter / Year views with bars, average/highest/lowest, and drill-down.
- **P2-05 Filters, search, saved views:** category tree, amount range, weekdays/weekends/specific days, text, has-note, source; saved and pinned views.
- **P2-06 Bulk edit & Recently deleted:** multi-select recategorize/delete with Undo; restore from tombstones.
- **P2-07 Period preferences:** month start day, fiscal year start and open-app-on. The engine applies them everywhere.
- **P2-08 Widgets** (§7.8): Glance donut widget (2×2, 4×2, responsive), 1×1 quick-add, update triggers, light/dark, tests.
- **P2-09 CSV export** of the filtered list.
- **P2-10 Phase 2 gate** (as in §11.3).

### Phase 3 — Insights

**At the end you can:** understand where the money goes and where to cut, with charts, comparisons, patterns and insight cards over any period.

- **P3-01 Summary Engine v2:**
  - previous-period and last-year comparisons
  - rolling averages
  - cumulative series and month-end projection
  - weekday/weekend/hour patterns
  - calendar data
  - top-N
  - year-over-year matrix
- **P3-02 Chart foundation:** Vico theme (axes, grid, markers in Midnight Lime), custom donut and heatmap. Every chart gets a spoken summary for TalkBack and tap-for-value. Category colours validated with a palette checker (distinct in light and dark).
- **P3-03 Insights dashboard** (§7.5), with the shared period control.
- **P3-04 Category detail.**
- **P3-05 Compare two periods** and the year-over-year matrix.
- **P3-06 Insight rules engine:**
  - movers vs average
  - anomalies (robust z-score/IQR per category)
  - recurring/subscription detection
  - weekend share, no-spend days, pace warnings, category concentration

  Thresholds are unit-tested, and each card links to its evidence.
- **P3-07 Golden numbers:** engine outputs vs independently computed values from your CSV, plus synthetic fixtures.
- **P3-08 Phase 3 gate**, including the Insights open-time budget (≤ 300 ms with 5 years of data).

### Phase 4 — Backup, restore & release

**At the end you have** Roz Budget v1.0 as your daily app: automatic Drive backups at your chosen frequency, restore and merge-import, complete settings, all history migrated from Wallet.

- **P4-01 Merge & restore engine** (§10.5): preview, safety snapshot, atomic apply, report. Property-based tests.
- **P4-02 Google Drive transport:**
  - production auth and re-consent handling
  - folder ensure, multipart upload, list, download, delete
  - error and backoff handling
  - mock-server tests
- **P4-03 Scheduler & retention:**
  - the frequency options (§10.4), default 2×/day
  - `isDue`, skip-unchanged, retention on Drive
  - failure notifications
  - WorkManager tests
- **P4-04 Backup & restore UI:**
  - connect/disconnect Drive
  - frequency picker
  - Back up now, status and history
  - Restore from Drive (list → preview → Merge/Replace)
  - Import and export backup file
- **P4-05 Settings completion & data tools:** digit grouping, decimals, data health check (verify/rebuild summaries), delete all data (backs up first), crash-log export, licences.
- **P4-06 Performance hardening:** regenerate profiles, start-up trace review, R8 rules, APK size, jank pass, StrictMode clean.
- **P4-07 Accessibility & polish:** TalkBack pass, touch targets, font scaling, contrast, empty and error states, copy.
- **P4-08 Release v1.0 & cutover:**
  - Install the signed release on your phone.
  - Import your fresh full Wallet export (duplicates skipped automatically).
  - Run the first Drive backup, then test-restore it into the dev app to prove it.
  - Write `docs/USER_GUIDE.md`.
- **P4-09 Phase 4 gate & handover:** final report, success criteria S1–S6 checked, tag `v1.0.0`.

**When to switch from Wallet.** Default: keep logging in Wallet until P4-08, then I import your fresh export and Roz Budget becomes your only app. Until then, treat the release build as a preview; I wipe it before the final import so nothing is double-counted.

Want to switch earlier? Say "switch now" at any phase gate. I'll do the import then, and you stop using Wallet from that day.

### Phase 5 — Google Play release

Added 20 Dec 2026, after the Phase 4 gate.

**At the end you have** Roz Budget on Google Play in every country, free, and your own phone updating from Play like any other app, with your data untouched.

**Your decisions (20 Dec, U6–U9):**
- a personal developer account created after Nov 2023, so Google's 14-day closed test applies;
- worldwide, with each user's own currency;
- Play keeps your existing signing key;
- free, with no ads and no in-app purchases.

**What Google requires, and where we stand** (checked 20 Dec 2026 against Play Console Help):

| Requirement | Roz Budget today | Task |
|---|---|---|
| New apps target API 36 or higher | targets 37 | none |
| Upload as an Android App Bundle (`.aab`) | builds APKs | P5-02 |
| 16 KB memory pages | both native libraries aligned to 16 KB | checked by `verify.sh` from P5-02 |
| Personal accounts: a closed test with at least 12 testers opted in for 14 days in a row, then a production-access application (review "usually seven days or less") | — | P5-09, P5-10 |
| Privacy policy URL | https://rozbudget.download/privacy | P5-05 adds Google Play |
| Data safety form | nothing collected, nothing shared | P5-04 |
| Financial features declaration (every app answers) | none of the listed features | P5-04 |
| Store assets: 512 px icon, 1024×500 feature graphic, 2–8 phone screenshots (at least 4 at 1080 px or more to be eligible for recommendations) | icon only | P5-03 |
| Foreground service types (targets 34+) | no typed foreground permission; the Drive worker runs as a plain foreground service only on Android 8–11 | none expected |
| Advertising ID declaration | no `AD_ID` permission | answer "No" |

**Tasks:**

- **P5-01 Every user's own currency (U7, T79):**
  - A fresh install takes its currency from the SIM or network country, then the phone's region, then US dollars. The SIM comes first because many phones run English (US) while their owner pays in another currency.
  - The Welcome screen shows it ("Currency: PKR · Rs · Change") before Start fresh or Restore.
  - Settings: "Currency symbol" becomes **Currency**, a searchable list of world currencies, with the symbol still editable. "Show paisa (decimals)" becomes **Show decimals**, on by default where the currency's minor unit is used day to day (off for PKR, INR, JPY and similar).
  - Existing installs keep their money format. An update that finds data but no saved currency writes PKR/Rs, so your phone doesn't change. Tested with a 1.0.0 database and settings file.
  - The app keeps one currency and doesn't convert: changing the currency relabels every amount. Amounts keep two decimal places, so the three-decimal currencies (KWD, BHD, OMR and a few others) round to two. The guide says so.
- **P5-02 Play bundle and signing (U8, T80):**
  - Version 1.1.0 (versionCode 5), built as an `.aab` by `:app:bundleRelease`.
  - A new **upload key** (RSA 4096 in `~/.rozbudget/keys/`, passwords in `~/.gradle/gradle.properties`). Release builds are signed with it from now on.
  - Your current key becomes Play's **app signing key**, so Play's copies match the one on your phone and the Google sign-in client for Drive keeps working. I encrypt the key on this Mac with Google's PEPK tool, which you download from Play Console. You upload the encrypted file and the upload certificate once, before the first bundle. Back up the new upload key as you did the first one. A lost upload key can be reset by Google; the app signing key can't.
  - `verify.sh` also checks the bundle: target SDK, 16 KB alignment, the permission list, no `AD_ID`, the upload-key signature, and a versionCode above the last release.
  - The emulator runs what Play will deliver, built from the bundle with `bundletool`, through the release smoke test.
- **P5-03 Store listing (T81):** kept in `play/listing/en-US/`, so it is versioned and privacy-scanned.
  - Title "Roz Budget: Expense Tracker" (27 of 30 characters), short description (at most 80), full description (at most 4,000), release notes.
  - 8 captioned phone screenshots, 1080×1920, light and dark, made by a script from the emulator with made-up data in US dollars.
  - Feature graphic 1024×500; the existing 512 px icon.
  - Category Finance; contact `hello@rozbudget.download`; website https://rozbudget.download. English (US) only at launch.
- **P5-04 Play Console answers (T82):** `docs/PLAY_CONSOLE.md` gives, for every App content form, the exact answer and the reason.
  - Privacy policy URL. App access: everything works without an account. Ads: none.
  - Content rating: a utility with no violence, no user interaction and no purchases, which should rate Everyone / PEGI 3.
  - Target audience: 18 and over, which keeps the app out of Google's Families programme.
  - Data safety: no data collected, no data shared. Google's Data safety FAQ: when "the user chooses to upload their data directly to their own external drive or cloud storage account (such as Google Drive…)", under that provider's terms, and the developer never collects the data, "your app does not need to declare the collection". Exports and crash logs leave the phone only through the share sheet, when you choose.
  - Financial features: "My app doesn't provide any financial features". Expense tracking isn't among the listed features (banking, loans, payments, trading, credit monitoring, financial advice, insurance). If Google disagrees, the fallback is Support services › Other.
  - Government, health, news: no.
- **P5-05 Website:** the privacy policy adds Google Play: how the app is installed and updated, Google's crash statistics from people who allow them, and Play's own terms. "Coming soon" stays until production, then becomes Google's official "Get it on Google Play" badge. The guide covers the currency settings.
- **P5-06 Feedback from the app:** Settings › About › **Send feedback** opens an email to `hello@rozbudget.download` with the app and Android versions filled in, and nothing else. Testers use it, and Google asks about feedback when we apply for production.
- **P5-07 Play Console setup** (you, about 45 minutes, with my step-by-step list): create the app, provide the signing key and upload certificate, paste the listing, fill in App content from P5-04, and upload the first bundle to **Internal testing**.
- **P5-08 Your phone moves to Play** (an agreed step, with a fresh backup first): you join internal testing, and Play updates your installed 1.0.0 to 1.1.0 in place, because the key matches. I check data, Drive backups, widgets and timings as at the Phase 4 gate.
- **P5-09 Closed test, 14 days:**
  - You invite testers: 12 is Google's minimum, so aim for 15–20 for a buffer. Use an email list in Play Console or a Google Group. Someone who opts out and back in starts their 14 days again.
  - I give you a message to send them: how to join, keep the app installed for 14 days, use it a few times, and send feedback.
  - Google reviews the first closed release, which takes hours to a few days.
  - During the test I watch Android vitals, the pre-launch report and feedback, and ship fixes as updates.
- **P5-10 Production access:** Google asks about recruiting, engagement, feedback, changes made and readiness. I draft the answers from the real record of the test; you submit them.
- **P5-11 Launch and gate:** production release in every country, the badge on the website, tag `v1.1.0`, and the Phase 5 gate report.

**Your time:**
- recruiting testers (start now: it is the longest step);
- about 45 minutes of Play Console setup;
- about 3 minutes per update upload;
- joining the test on your phone;
- submitting the production application.

**Timeline:** about four weeks, mostly waiting on Google.

| When | What |
|---|---|
| Days 1–2 | P5-01 to P5-06 (me); you recruit testers |
| Days 2–3 | P5-07 setup, internal test, your phone on Play (P5-08); closed release submitted |
| Days 3–5 | Google reviews the closed release |
| Next 14 days | the closed test runs; fixes ship as updates |
| About day 20 | apply for production; review usually 7 days or less |
| About day 27 | live on Google Play |

**Gate:**
- the listing is live in every country;
- your phone updated through Play with every record, Drive backups and widgets intact;
- no crashes or ANRs in Android vitals over the test;
- a fresh install with a Pakistani, US or Japanese SIM or region starts in that currency;
- `verify.sh` is green, bundle checks included.

**Risks:**
- *Too few testers, or too little use:* Google can ask for more testing. Recruit 15–20 and send reminders on days 3 and 10.
- *A declaration is rejected:* the answers in P5-04 cite Google's own wording; fix and resubmit the same day.
- *The key step is missed:* Play would make its own key, and your phone's copy couldn't update from Play. That would mean backup, uninstall, install from Play, restore, and one more Drive sign-in client. P5-07 provides the key before anything is uploaded.

---

## 13. Phase 6 (future, not part of this plan) — AI assistant

**Design sketch, so nothing built now blocks it:**

- **Bring your own key:**
  - Claude, OpenAI, Gemini or OpenRouter.
  - Stored encrypted with the Android Keystore, never included in backups.
  - The feature is invisible until a key is added and verified.
- **Small tokens by design:** the model never receives your full ledger.
  - It gets a compact **financial digest** (about 1–2k tokens: yearly totals, the last 24 months, per-category per-year figures, patterns, top movers), cached per data version.
  - It gets **tools** that call the Summary Engine on the device: totals, series, by category, patterns, top expenses, and transaction search with limits.
  - Granular data is fetched only when a question needs it. Provider prompt caching applies to the system prompt and digest.
- **Guardrails:**
  - A hidden system prompt restricts answers to your expense data.
  - The model must use tool results for every number (no invented figures).
  - Off-topic and prompt-injection attempts are refused.
  - A guardrail evaluation suite gates the release.
- **Privacy panel:** shows exactly what leaves the phone, with a "summaries only" mode.
- **Already in place from Phase 1:**
  - the clean schema and `DATA_MODEL.md`
  - stable IDs
  - provenance metadata
  - the Summary Engine API and SQL views
  - the insight rules

**At Phase 6 kickoff:** current provider docs, models and pricing are re-checked.

---

## 14. How I'll work: autonomy, progress, auto-resume

- **Single source of truth:**
  - `docs/PLAN.md` (this file)
  - `docs/PROGRESS.md`: current task, done list, decisions log, open issues, next step; updated after every task
  - `CLAUDE.md`: conventions and commands
  - git history

  Any new or resumed session continues exactly where the last one stopped.
- **Git:**
  - a local repository
  - small commits per task
  - a tag at each phase gate
  - **no remote** unless you ask (I can set up a private GitHub repo later)
- **Auto-resume when the 5-hour quota runs out:** Claude Code (your version 2.1.352) automatically continues the interrupted task when the limit resets. It's on by default; check it under `/config` → "Continue automatically at usage limit". For it to work:
  1. **Keep this Claude Code session open.** Closing it ends the wait.
  2. **Keep the Mac plugged in, lid open.** Right now it is on battery with a 1-minute sleep timer. While I work I run `caffeinate -ims` in the background to stop idle and system sleep; full protection needs mains power. If the Mac sleeps more than 30 minutes past a reset, press Enter.
  3. **Auto-continue stops after three automatic continuations.** If you see it waiting, type `continue` (or run `/rate-limit-options`), and I pick up from `PROGRESS.md`.
- **Your phone:**
  - I use the **dev** build for testing; your **release** app's data is never touched by tests.
  - When the phone isn't connected, I keep working on the emulator and queue device checks for later.
- **When I'll ping you:** only for the items in §17, or a real blocker with no safe default. Otherwise I pick the safe option, note it in `PROGRESS.md`, and carry on.
- **Phase gates:** each ends with a short message: what shipped, test and performance numbers, screenshots, anything worth your eyes. Work continues into the next phase without waiting.

---

## 15. Risks & mitigations

| Risk | Likelihood | Mitigation |
|---|---|---|
| Room 3 is young (stable Jul 2026) | Medium | Day-1 spike; Room 2.8.5 fallback with the same API shape |
| Drive auth in Personal mode from background workers is undocumented | Medium | P2-01 spike on your phone; documented fallbacks (§10.3); Auto Backup + manual export always available |
| Vico pie charts are marked experimental | Low | Custom Canvas donut fallback (simple) |
| New toolchain (AGP 9.5 / Kotlin 2.5 / Gradle 9.9) quirks | Medium | Pinned versions, convention plugins, upgrade only between phases |
| Wireless ADB drops | High | Emulator carries the automated suites; device checks are queued |
| Summary drift | Low | Database triggers + property-based tests + data health check |
| Date/time edge cases | Medium | Injected clock, exhaustive period tests, offset stored per row |
| Losing the release signing key | Low/high impact | Stored outside the repo; you back it up (P1-04) |
| Performance regressions | Medium | Macrobenchmarks at every gate; Baseline Profiles |
| Usage-limit interruptions | High | Auto-continue + PROGRESS.md checkpoints + small commits |
| 16 KB memory-page devices (Android 15+) and bundled SQLite's native library | Low | Test on a 16 KB-page emulator image |

---

## 16. Backlog (after v1)

**Deferred by you or out of v1 scope:** budgets with alerts (U4) · income tracking UI (U3) · multi-currency with FX · accounts/payment methods.

**Ideas worth considering:**
- tags/labels (e.g. "Trip to Dubai")
- recurring expenses and reminders
- duplicate finder
- app lock (biometric, opt-in)
- Quick Settings tile "Add expense"
- per-category launcher shortcuts
- voice entry ("500 fuel")
- receipt photos
- encrypted backups (password)
- Year-in-review
- Urdu localization
- tablet layout
- Wear OS tile
- private GitHub repo + CI

---

## 17. Your checklist (one-time steps)

1. **Approve this plan**, or tell me what to change.
2. **Keep the Mac plugged in** with this session open while I build (§14).
3. **Phone** (early in Phase 1, when I ask):
   - Settings → About phone → tap *Build number* 7× to enable Developer options.
   - Developer options → **Wireless debugging** → *Pair device with pairing code*.
   - Run the `! adb pair …` command I give you. USB works too.
4. **Google Cloud setup, about 10 minutes** (any time before Phase 2 ends). I'll send click-by-click steps with your two SHA-1 fingerprints (§10.3).
5. **Back up the release signing key** I generate (location and passwords given in P1-04) to your password manager or private cloud.
6. **Two consent taps:** "Allow Roz Budget Dev to access Drive files" (Phase 2 spike) and "Allow Roz Budget" (Phase 4).
7. **Cutover** (P4-08):
   - Export a fresh **full-range** CSV from Wallet into this folder.
   - If Wallet has data before Mar 2022, include it; the importer handles overlaps.

---

## Appendix A — Wallet → Roz Budget category mapping

**Bold** = the group itself (Wallet's group-level entries are attached to it). Counts are expenses; income rows are noted separately. Icons are Material Symbols names. Colours: each group gets its own hue, and its categories use tonal variants (palette validated in P3-02).

| Group (hue) | Category | Wallet envelope | Expenses | Icon |
|---|---|---|---|---|
| 1 · Food & Drinks (orange) | **Food & Drinks** | 1003 | 225 (+1 income, hidden) | `restaurant` |
| | Restaurants | 1000 | 390 | `restaurant_menu` |
| | Office lunch | 1001 | 288 | `lunch_dining` |
| | Home food | 1002 | 458 | `soup_kitchen` |
| | food delivery *(Wallet custom)* | 1002 | 194 | `moped` |
| 2 · Shopping (sky) | **Shopping** | 2010 | 31 | `shopping_bag` |
| | Clothes & shoes | 2000 | 126 | `checkroom` |
| | Jewels, accessories | 2001 | 8 | `diamond` |
| | Health and beauty | 2002 | 15 | `spa` |
| | Kids | 2003 | 39 | `child_care` |
| | Home, garden | 2004 | 13 | `yard` |
| | Supermarkets | 2005 | 149 | `grocery` |
| | Electronics, accessories | 2006 | 71 | `devices` |
| | Gifts, joy | 2007 | 107 (+1 income, hidden) | `redeem` |
| | Stationery, tools | 2008 | 16 | `design_services` |
| | Online | 2009 | 18 | `shopping_cart_checkout` |
| | Pharmacy | 2011 | 76 | `local_pharmacy` |
| 3 · Housing (amber) | **Housing** | 3005 | 101 | `home` |
| | Rent | 3000 | 39 | `key` |
| | Energy, utilities | 3002 | 55 | `bolt` |
| | Services | 3003 | 1 | `home_repair_service` |
| | Maintenance, repairs | 3004 | 20 | `build` |
| 4 · Transportation (indigo) | **Transportation** | 4004 | 50 | `commute` |
| | Public transport | 4000 | 7 | `directions_bus` |
| | Taxi | 4001 | 176 | `local_taxi` |
| | Long distance | 4002 | 61 | `flight` |
| | Shipping | 4003 | 4 | `local_shipping` |
| 5 · Vehicle (violet) | **Vehicle** | 5004 | 2 | `directions_car` |
| | Fuel | 5000 | 227 | `local_gas_station` |
| | Parking | 5001 | 90 | `local_parking` |
| | Vehicle maintenance | 5002 | 50 | `car_repair` |
| | Vehicle insurance | 5010 | 4 | `shield` |
| 6 · Life & Entertainment (green) | **Life & Entertainment** | 6013 | 6 | `celebration` |
| | Health care, doctor | 6000 | 78 | `medical_services` |
| | Wellness, beauty | 6001 | 49 | `self_improvement` |
| | Active sport, fitness | 6002 | 51 | `fitness_center` |
| | Culture, sport events | 6003 | 17 | `stadium` |
| | Life events | 6004 | 6 | `cake` |
| | Hobbies | 6005 | 2 | `palette` |
| | Education, development | 6006 | 23 | `school` |
| | Books, audio, subscriptions | 6007 | 13 | `menu_book` |
| | TV, Streaming | 6008 | 10 | `live_tv` |
| | Holiday, trips, hotels | 6009 | 42 | `luggage` |
| | Charity | 6010 | 188 | `volunteer_activism` |
| | Movies | 6011 | 18 | `movie` |
| 7 · Communication, PC (cyan) | **Communication, PC** | 7005 | 6 | `computer` |
| | Phone, cell phone | 7001 | 114 | `smartphone` |
| | Internet | 7002 | 18 | `wifi` |
| | Online subscriptions | 7003 | 154 | `subscriptions` |
| | Postal services | 7004 | 6 | `local_post_office` |
| 8 · Financial expenses (red) | **Financial expenses** *(no direct entries)* | — | 0 | `account_balance` |
| | Taxes | 8000 | 6 | `receipt_long` |
| | Loan, interests | 8002 | 1 | `percent` |
| | Charges, Fees | 8005 | 19 | `request_quote` |
| 9 · Investments (lime) | **Investments** | 9005 | 1 | `trending_up` |
| | Financial investments | 9002 | 1 | `show_chart` |
| | Savings | 9003 | 2 | `savings` |
| 10 · Income (pink) | **Income** *(holds the 43 hidden income records)* | 10011 | 0 | `payments` |
| | Pocket money | 10001 | 24 | `account_balance_wallet` |
| | Tani support income | 10007 | 47 | `family_restroom` |

**Totals:** 10 groups + 50 categories; 4,013 expenses + 45 hidden income records = 4,058.

**Tidy-up hint:** the "Income" group holds two expense categories (Pocket money, Tani support income). After import you may want to rename the group to something like "Family support". That's a 5-second rename in Phase 2's category manager.

---

## Appendix B — Midnight Lime → Material 3 roles

| Role | Light | Dark | Notes |
|---|---|---|---|
| Brand fill (FAB, Save, selected, chart accent) / on brand | `#A3E635` / `#0F172A` | `#B9F34A` / `#0B0F0C` | PRIMARY / TEXT_ON_PRIMARY; pressed = PRIMARY_HOVER |
| `primary` / `onPrimary` (text, icons, outlines, switches) | `#4D7C0F`* / `#FFFFFF` | `#B9F34A` / `#0B0F0C` | *derived darker lime: 5.0:1 on white |
| `primaryContainer` / `onPrimaryContainer` | `#A3E635` / `#0F172A` | `#2A3A12` / `#B9F34A` | Light FAB default = brand; dark uses PRIMARY_SOFT |
| `secondary` / `onSecondary` | `#1F2937` / `#FFFFFF` | `#D1D5DB` / `#111827` | SECONDARY |
| `secondaryContainer` / `onSecondaryContainer` (nav indicator, selected chips) | `#ECFCCB` / `#1F2937` | `#2A3A12` / `#F3F4F6` | PRIMARY_SOFT |
| `tertiary` / `onTertiary` | `#374151` / `#FFFFFF` | `#9CA3AF` / `#0B0F0C` | SECONDARY_SOFT |
| `background` / `onBackground` | `#F8FAF7` / `#111827` | `#0B0F0C` / `#F3F4F6` | BACKGROUND / TEXT_PRIMARY |
| `surface` / `onSurface` | `#FFFFFF` / `#111827` | `#111614` / `#F3F4F6` | SURFACE |
| `surfaceVariant`, `surfaceContainer` / `onSurfaceVariant` | `#F1F5F0` / `#4B5563` | `#171C19` / `#D1D5DB` | SURFACE_ALT / TEXT_SECONDARY |
| `surfaceContainerHigh` / `Highest` | `#E9EFE6`* / `#E2EADE`* | `#1D2420`* / `#232B26`* | *derived steps toward BORDER |
| `outline` / `outlineVariant` | `#6B7280` / `#DCE5D8` | `#9CA3AF` / `#26302A` | TEXT_MUTED / BORDER |
| `error` / `onError` | `#DC2626` / `#FFFFFF` | `#F87171` / `#0B0F0C` | Light uses EXPENSE red for 4.5:1 text contrast |
| `inverseSurface` / `inverseOnSurface` / `inversePrimary` (snackbars) | `#1F2937` / `#F3F4F6` / `#A3E635` | `#F3F4F6` / `#111827` / `#4D7C0F` | |
| Success · Warning · Info | `#22C55E` · `#F59E0B` · `#3B82F6` | `#22C55E` · `#FBBF24` · `#60A5FA` | Spending down = success; up = warning/error |
| Chart 1–6 | `#A3E635` `#22C55E` `#0EA5E9` `#F59E0B` `#8B5CF6` `#EF4444` | `#B9F34A` `#4ADE80` `#38BDF8` `#FBBF24` `#A78BFA` `#FB7185` | CHART_1…6 |
| Income · Savings · Investment | reserved | reserved | Kept for a future income feature (U3) |
