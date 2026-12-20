#!/usr/bin/env bash
# Everything a commit must pass. Usage: scripts/verify.sh [--coverage]
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/env.sh

echo "== Privacy: real data must never be tracked"
if git ls-files | grep -iE '(^|/)expenses-data\.csv$|(^|/)realdata/'; then
  echo "FAIL: real data is tracked by git" >&2
  exit 1
fi
# Totals derived from the real export (only on the owner's machine) must not appear in tracked files.
if [[ -f expenses-data.csv ]]; then
  python3 -I scripts/privacy-scan.py expenses-data.csv
fi

echo "== Name: the app's working name must not come back (T76)"
# Spelled backwards so this file passes its own check. Covers tracked and new, not-ignored files and paths.
old=$(echo yldneps | rev)
if git grep -il --untracked "$old" || git ls-files --cached --others --exclude-standard | grep -i "$old"; then
  echo "FAIL: the files above name the working name; the app is Roz Budget (T76)" >&2
  exit 1
fi

tasks=(spotlessCheck :core:model:test :core:domain:test testDebugUnitTest lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease)
if [[ "${1:-}" == "--coverage" ]]; then
  tasks+=(:core:domain:koverXmlReport :core:data:koverXmlReportDebug :core:database:koverXmlReportDebug :core:backup:koverXmlReportDebug)
fi

echo "== Gradle: ${tasks[*]}"
# Screenshot tests compare against the committed goldens.
./gradlew "${tasks[@]}" -Proborazzi.test.verify=true --continue --console=plain -q

echo "== Test summary"
for m in core/domain core/database core/datastore core/data core/backup core/designsystem core/ui feature/home feature/entry feature/settings feature/onboarding feature/categories feature/explore feature/insights widget sync/gdrive; do
  python3 -I scripts/test-summary.py "$m" | tail -1 | sed "s|^|$m: |"
done
if [[ "${1:-}" == "--coverage" ]]; then python3 -I scripts/coverage-summary.py; fi
echo "== Play: the release bundle (P5-02)"
BUNDLETOOL="$(scripts/bundletool.sh --ensure)" python3 -I scripts/bundle-check.py app/build/outputs/bundle/release/app-release.aab
python3 -I scripts/play-listing-check.py

echo "== Performance: summary queries on 50k rows, run alone (budget 20 ms)"
./gradlew :core:database:testDebugUnitTest --rerun --tests "*SummaryPerformanceTest*" -Prozbudget.perf=true -i --console=plain \
  | grep -E "SummaryPerformance " | sed 's/^ *//'

echo "== OK"
