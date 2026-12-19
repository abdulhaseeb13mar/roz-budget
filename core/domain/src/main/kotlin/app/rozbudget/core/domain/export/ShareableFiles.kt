package app.rozbudget.core.domain.export

/** Files the user can send elsewhere through the share sheet. */
interface ShareableFiles {
    /**
     * Writes [text] as UTF-8 (with a byte-order mark when [withBom], so spreadsheet apps read
     * non-English text correctly) and returns a content URI the share sheet can read.
     * Earlier files of the same kind are removed.
     */
    suspend fun writeText(fileName: String, text: String, withBom: Boolean = false): String
}
