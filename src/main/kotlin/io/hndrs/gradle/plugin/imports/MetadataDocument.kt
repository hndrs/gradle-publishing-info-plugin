package io.hndrs.gradle.plugin.imports

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

internal class MetadataImportException(message: String) : RuntimeException(message)

internal fun parseMetadata(text: String): MetadataDocument = try {
    val json = Json.parseToJsonElement(text)
    json.checkStructure()
    Json.decodeFromJsonElement<MetadataDocument>(json)
} catch (_: SerializationException) {
    // Serialization errors can contain the document, including private metadata.
    throw MetadataImportException("Invalid JSON metadata")
}

private fun JsonElement.checkStructure(depth: Int = 0) {
    // The deepest supported value is a property of a developer or contributor.
    if (depth > 4) throw MetadataImportException("Unexpected nesting in JSON metadata")
    when (this) {
        JsonNull -> throw MetadataImportException("Omit missing metadata fields instead of using null")
        is JsonArray -> forEach { it.checkStructure(depth + 1) }
        is JsonObject -> values.forEach { it.checkStructure(depth + 1) }
        else -> Unit
    }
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
