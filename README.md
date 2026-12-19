# Roz Budget

A fast, private Android expense tracker: two taps to log an expense, complete freedom over date ranges
and periods, your own categories, and backups you can trust. All data stays on the phone.

- **Plan and phases:** [docs/PLAN.md](docs/PLAN.md)
- **Status and decisions:** [docs/PROGRESS.md](docs/PROGRESS.md)
- **Data model and backup format:** [docs/DATA_MODEL.md](docs/DATA_MODEL.md)

## Build

Requirements: JDK 21 and the Android SDK (platform 37.2). `scripts/env.sh` sets the paths used on the
development Mac.

```bash
source scripts/env.sh
./gradlew :app:assembleDebug     # "Roz Budget Dev" (app.rozbudget.dev), installs next to the real app
scripts/verify.sh                # all checks
```

Kotlin 2.5 · Jetpack Compose (Material 3) · Navigation 3 · Room 3 · Hilt · DataStore · kotlinx.serialization.
