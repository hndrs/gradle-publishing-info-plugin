package io.hndrs.gradle.plugin.imports

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class MetadataImportException(message: String) : RuntimeException(message)

// A null collection with an empty default should behave like an omitted field.
private val metadataJson = Json { coerceInputValues = true }

internal fun parseMetadata(text: String): MetadataDocument = try {
    metadataJson.decodeFromString<MetadataDocument>(text)
} catch (_: SerializationException) {
    // Serialization errors can contain the document, including private metadata.
    throw MetadataImportException("Invalid JSON metadata")
}

@Serializable
internal data class MetadataDocument(
    @SerialName("\$schema") val schema: String? = null,
    val name: String? = null,
    val description: String? = null,
    val url: String? = null,
    val inceptionYear: String? = null,
    val organization: Organization? = null,
    val scm: Scm? = null,
    val issueManagement: Management? = null,
    val ciManagement: Management? = null,
    val licenses: List<License>? = null,
    val developers: List<Developer>? = null,
    val contributors: List<Contributor>? = null,
    val mailingLists: List<MailingList>? = null,
    val properties: Map<String, String> = emptyMap()
) {

    @Serializable
    data class Organization(
        val name: String? = null,
        val url: String? = null
    )

    @Serializable
    data class Scm(
        val connection: String? = null,
        val developerConnection: String? = null,
        val url: String? = null,
        val tag: String? = null
    )

    @Serializable
    data class Management(
        val system: String? = null,
        val url: String? = null
    )

    @Serializable
    data class License(
        val name: String? = null,
        val url: String? = null,
        val distribution: String? = null,
        val comments: String? = null
    )

    @Serializable
    data class Developer(
        val id: String? = null,
        val name: String? = null,
        val email: String? = null,
        val url: String? = null,
        val organization: String? = null,
        val organizationUrl: String? = null,
        val timezone: String? = null,
        val roles: Set<String> = emptySet(),
        val properties: Map<String, String> = emptyMap()
    )

    @Serializable
    data class Contributor(
        val name: String? = null,
        val email: String? = null,
        val url: String? = null,
        val organization: String? = null,
        val organizationUrl: String? = null,
        val timezone: String? = null,
        val roles: Set<String> = emptySet(),
        val properties: Map<String, String> = emptyMap()
    )

    @Serializable
    data class MailingList(
        val name: String? = null,
        val subscribe: String? = null,
        val unsubscribe: String? = null,
        val post: String? = null,
        val archive: String? = null,
        val otherArchives: Set<String> = emptySet()
    )
}
