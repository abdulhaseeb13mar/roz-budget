package app.rozbudget.core.data.diagnostics

import app.rozbudget.core.domain.diagnostics.OpenSourceLibrary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the licence list the AboutLibraries Gradle plugin writes at build time (`res/raw/aboutlibraries.json`). */
object LicenceList {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<OpenSourceLibrary> {
        val file = json.decodeFromString(FileDto.serializer(), text)
        return file.libraries
            .map { lib ->
                OpenSourceLibrary(
                    name = lib.name?.takeIf { it.isNotBlank() } ?: lib.uniqueId,
                    version = lib.artifactVersion,
                    licences = lib.licenses.map { id -> file.licenses[id]?.name ?: id },
                    website = lib.website?.takeIf { it.startsWith("https://") },
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    @Serializable
    private data class FileDto(val libraries: List<LibraryDto> = emptyList(), val licenses: Map<String, LicenceDto> = emptyMap())

    @Serializable
    private data class LibraryDto(
        val uniqueId: String,
        val artifactVersion: String? = null,
        val name: String? = null,
        val website: String? = null,
        val licenses: List<String> = emptyList(),
    )

    @Serializable
    private data class LicenceDto(val name: String? = null)
}
