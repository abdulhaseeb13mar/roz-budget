package app.rozbudget.core.domain.category

/** First-run setup for people who start without existing data. */
interface CategorySeeder {
    /** Creates the starter categories if there are none yet. Returns how many were created. */
    suspend fun seedDefaultsIfEmpty(): Int
}
