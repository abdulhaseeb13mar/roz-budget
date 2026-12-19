# Phase 3 gate report: Insights

**Status: passed (19 Dec 2026).** Insights opens in about a tenth of a second with five years of made-up
data on the emulator, and in under a fifth of a second with your own history on your Pixel 7a, where
release 0.3.0 is now installed.

## What you get

The **Insights** tab, for any period (it shares the period with Explore: step a month on either and both
follow):

- **Overview**: the total, number of expenses and average per day; the change against the previous period
  and the same period a year earlier (while a month runs, both compare the same days: 1–18 Dec against
  1–18 Nov); and for the current month, where it is heading and what a usual month costs.
- **Highlights**, right under the Overview: short findings, each with its figures, that open their
  evidence when tapped. A category well above or below its six-month average; an unusual expense (several
  times your typical large one); a payment that recurs monthly; weekend-heavy spending; no-spend days; a
  month on pace to exceed a usual month; one category taking over half the spending.
- **Spending pace**: this period's running total day by day against the previous one and your six-month
  average. Touch or drag the chart to read any day.
- **Categories**: a donut and a ranked list by group or by category, each with its share, change and a
  six-period sparkline. Tap one for its detail.
- **Trend**: weeks, months, quarters or years, stacked by your top five groups, with a three-period
  average. An unfinished period is drawn lighter and measured against the finished ones before it.
- **Patterns**: average per weekday, the weekend split, time of day, a calendar of daily spending (a year
  strip for long ranges) and no-spend days with the longest run.
- **Top expenses**; tap one to edit it.
- **Category detail**: total, share, average expense, how often per week, the change, the last 12 months,
  the split across its categories (for a group) and its expenses.
- **Compare** (icon in the top bar): this period against the previous one, the same one a year earlier or
  any dates you pick, in total and per group or category. Before your first record it says so instead of
  showing Rs 0.
- **Months by year** (icon in the top bar): a month × year table shaded from your lowest to your highest
  finished month, with the running month outlined. Tap a month to open it on Insights.

Every chart has a spoken description for TalkBack, Next/Previous actions to move through its points, and a
readout of the selected point. Light and dark themes; chart colours are checked to stay distinguishable.

| | |
|---|---|
| ![Insights](phase-3/insights-top.png) | ![Highlights and pace](phase-3/insights-pace.png) |
| ![Categories and trend](phase-3/insights-trend.png) | ![Patterns](phase-3/insights-patterns.png) |
| ![Category detail](phase-3/category.png) | ![Compare](phase-3/compare.png) |

![Months by year, dark theme](phase-3/years-dark.png)

## Verification

| Check | Result |
|---|---|
| Automated tests | **333 pass** across 16 modules (265 at Phase 2), plus 3 on your real data that run only on this Mac |
| Screenshot goldens | **64** compared on every run (44 at Phase 2), each reviewed in light and dark |
| Lint, formatting | Clean (Android lint, Compose lint rules, ktlint) |
| `scripts/verify.sh` | Green, privacy scan included |

- **Engine** (`core:domain`): 16 tests on a made-up household (like-for-like comparisons, projection,
  pace, categories, trend, patterns, tables, compare, category detail) and 16 on the highlight rules, each
  threshold tested on both sides.
- **Insights screens**: 10 presenter tests (every highlight's wording, labels, edge cases), 6 view-model
  tests against fake repositories (shared period, options, compare bases, the months table), 8 screenshot
  tests.
- **Your real history (P3-07), on this Mac only** (git-ignored, never committed): your Roz Budget backup is
  restored into a fresh database the way the app does it, and the engine's figures are compared with ones
  computed separately, straight from your original export by a small Python script: every month's total
  and count, every year, every category per year, the months × years table, December's overview
  (like-for-like changes, projection, usual month), November's pace lines, 2025's weekday, weekend, hour
  and no-spend patterns, the ten largest expenses of 2025 and the 12-month trend with its average.
  **All match exactly.** The whole dashboard's computation on your history takes about 4 ms (JVM).
- **End to end on the emulator** (dev build, made-up data): every card; a highlight opening its category;
  stepping the period inside category detail and finding Insights on the same month; Months by year →
  a month → Insights; Compare against a year earlier, including a year before the data starts; a top
  expense opening the editor and Back returning to the same scroll position.

## Performance

Emulator, release-like build with the new baseline profile, five years of made-up data (5,514 expenses,
more than your history):

| Metric | Result | Budget |
|---|---|---|
| Insights open: tap → cards drawn, first open after a cold start (median of 10) | **121 ms** (87–161) | ≤ 300 ms |
| Scrolling the dashboard, frame CPU time P50 / P90 | 7.0 / 17.4 ms | tracked |

**Start-up against Phase 2** (emulator, the Phase 2 gate commit and this build run alternately, two rounds
each; medians averaged):

| Metric | Phase 2 | Phase 3 |
|---|---|---|
| Cold start, initial display (as installed, with profile) | 331 ms | 302 ms |
| Cold start, fully drawn (as installed, with profile) | 436 ms | 414 ms |
| Cold start without any compilation, initial display | 345 ms | 341 ms |
| Quick Add cold start, initial display | 457 ms | 443 ms |
| Warm start, initial display | 106 ms | 111 ms |
| Add expense typing, frame CPU time P90 | 24.6 ms | 23.0 ms |

**On your Pixel 7a, release 0.3.0 with your data** (19 Dec, installed as an update after your fresh
backup; read-only, nothing added or changed):

| Metric | Result | Budget |
|---|---|---|
| Insights open: tap → cards drawn, first open after a cold start (median of 5) | **193 ms** (161–224) | ≤ 300 ms |

Smoke check: data health check "All good: summaries match all records"; Insights, Months by year, Compare
and a category's page all open; no crash or freeze recorded. The timing uses the app's own `RozBudgetPerf`
log of the same trace section the benchmark reads.

No regression: Insights adds nothing to start-up (it loads only when opened). Differences of a few percent
either way are within the emulator's run-to-run noise.

The baseline profile now covers Insights (it is generated with five years of data so every card's code is
included), kept out of the start-up profile so it doesn't slow the launch.

## Bugs found and fixed while testing

- Chart readouts were cut off mid-sentence; they now take two lines.
- A category with no change showed a green "▼ 0%"; it now says "no change".
- Sparklines shifted with the width of the amount beside them.
- Top expenses were indented twice; the title row sat under the status bar on a phone.
- A category had different colours on Insights and Compare.
- The months table's text flipped between dark and light from cell to cell; the shading was so compressed
  (from zero) that months looked alike, and the running month looked cheap.
- The trend's average counted the unfinished month, dragging the yardstick down.
- Daily groceries and weekly dinners showed as "recurring" payments.
- Compare against a period before your first record showed Rs 0 and every category as "new".
- The pace card could show a lone line with nothing to compare against; it now waits for history.

## Decisions (docs/PROGRESS.md)

T55 Canvas charts instead of a chart library; T56 the summary engine (prefix sums, like-for-like days);
T57 highlights right after Overview; T58 one shared period for Explore and Insights; T59 "no records" is
not Rs 0; T60 unfinished periods are never measured against themselves; T61 what "recurring" means.

## Privacy

The real-data check runs only on this Mac: the script, the expected figures and the test live in
git-ignored `realdata/` folders and print no amounts. Screenshots and test fixtures use made-up data,
and `verify.sh`'s privacy scan passes.

## Known limitations (by plan)

- Highlight thresholds are fixed (for example +30% against the six-month average); they are not settings.
- The shared period starts at This month each time the app starts.
- Budgets are not part of Roz Budget (planning decision).

## Gate steps

1. `verify.sh` green; Insights benchmark within budget; start-up compared with Phase 2 (above). Done.
2. Phase 2 gate closes (Drive check, 19 Dec) and is tagged. Done.
3. You save a fresh backup from Roz Budget (Settings › Export backup file). Done.
4. Release 0.3.0 installed over your Roz Budget (an update: your data stays); smoke check and Insights timing
   on the phone, read-only (above). Done.
5. Tag `phase-3`. Done.
