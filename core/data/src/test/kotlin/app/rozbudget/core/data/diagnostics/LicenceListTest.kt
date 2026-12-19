package app.rozbudget.core.data.diagnostics

import app.rozbudget.core.domain.diagnostics.OpenSourceLibrary
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LicenceListTest {
    // The shape the AboutLibraries plugin writes, trimmed; unknown fields must be ignored.
    private val sample = """
        {
          "libraries": [
            {"uniqueId": "org.example:zeta", "artifactVersion": "2.0", "name": "Zeta", "website": "https://example.org/zeta",
             "developers": [{"name": "Someone"}], "licenses": ["Apache-2.0"], "funding": []},
            {"uniqueId": "org.example:alpha", "artifactVersion": "1.1", "name": "alpha", "website": "http://insecure.example.org",
             "licenses": ["Apache-2.0", "MIT"]},
            {"uniqueId": "org.example:unnamed", "licenses": []}
          ],
          "licenses": {
            "Apache-2.0": {"name": "Apache License 2.0", "url": "https://www.apache.org/licenses/LICENSE-2.0", "hash": "Apache-2.0"}
          },
          "metadata": {"generated": "2026-12-18"}
        }
    """.trimIndent()

    @Test fun readsSortsAndNamesLicences() {
        assertThat(LicenceList.parse(sample)).containsExactly(
            OpenSourceLibrary("alpha", "1.1", listOf("Apache License 2.0", "MIT"), website = null), // only https links open
            OpenSourceLibrary("org.example:unnamed", null, emptyList(), null),
            OpenSourceLibrary("Zeta", "2.0", listOf("Apache License 2.0"), "https://example.org/zeta"),
        ).inOrder()
    }
}
