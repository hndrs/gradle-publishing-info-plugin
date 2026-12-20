package io.hndrs.gradle.plugin

import org.w3c.dom.DOMException
import java.net.URI
import java.net.URISyntaxException
import javax.xml.parsers.DocumentBuilderFactory

internal enum class MetadataIssue(val key: String, val title: String, val solution: String) {
    INVALID_URL("invalid-url", "Invalid URL", "Use an absolute URL such as https://example.org."),
    INVALID_YEAR("invalid-inception-year", "Invalid inception year", "Use a four-digit year such as 2021."),
    EMPTY_LICENSE("empty-license", "Empty license", "Add license details or remove the empty block."),
    EMPTY_DEVELOPER("empty-developer", "Empty developer", "Add developer details or remove the empty block."),
    INVALID_PROPERTY(
        "invalid-property-name", "Invalid XML property name",
        "Use an XML element name such as project.build.sourceEncoding."
    )
}

internal data class MetadataProblem(val issue: MetadataIssue, val field: String) {
    val isError get() = issue == MetadataIssue.INVALID_PROPERTY
    val message get() = "${issue.title} in publishingInfo.$field"
}

internal fun PublishingInfoExtension.validate(): List<MetadataProblem> = buildList {
    fun checkUrl(field: String, value: String?) {
        if (value != null && !isAbsoluteUrl(value)) add(MetadataProblem(MetadataIssue.INVALID_URL, field))
    }

    // Property keys become XML element names. Let the XML implementation handle Unicode names.
    val document by lazy(LazyThreadSafetyMode.NONE) {
        DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
    }

    fun checkKeys(field: String, keys: Set<String>) {
        for (key in keys) {
            try {
                document.createElementNS(null, key)
            } catch (_: DOMException) {
                add(MetadataProblem(MetadataIssue.INVALID_PROPERTY, "$field[\"$key\"]"))
            }
        }
    }

    val year = inceptionYear.orNull
    if (year != null && (year.length != 4 || year.any { it !in '0'..'9' })) {
        add(MetadataProblem(MetadataIssue.INVALID_YEAR, "inceptionYear"))
    }
    checkKeys("properties", properties.keySet().get())
    checkUrl("url", url.orNull)
    checkUrl("organization.url", organization.orNull?.url?.orNull)
    checkUrl("scm.url", scm.orNull?.url?.orNull)
    checkUrl("issueManagement.url", issueManagement.orNull?.url?.orNull)
    checkUrl("ciManagement.url", ciManagement.orNull?.url?.orNull)
    mailingLists.get().forEachIndexed { index, list ->
        checkUrl("mailingList[$index].archive", list.archive.orNull)
        list.otherArchives.get().forEachIndexed { archive, value ->
            checkUrl("mailingList[$index].otherArchives[$archive]", value)
        }
    }
    licenses.get().forEachIndexed { index, license ->
        val field = "license[$index]"
        with(license) {
            if (listOf(name, url, distribution, comments).all { it.orNull.isNullOrBlank() }) {
                add(MetadataProblem(MetadataIssue.EMPTY_LICENSE, field))
            }
            checkUrl("$field.url", url.orNull)
        }
    }

    developers.get().forEachIndexed { index, developer ->
        val field = "developer[$index]"
        val keys = developer.properties.keySet().get()
        val empty = with(developer) {
            val fields = listOf(id, name, email, url, organization, organizationUrl, timezone)
            fields.all { it.orNull.isNullOrBlank() } && roles.get().isEmpty() && keys.isEmpty()
        }
        if (empty) add(MetadataProblem(MetadataIssue.EMPTY_DEVELOPER, field))
        checkUrl("$field.url", developer.url.orNull)
        checkUrl("$field.organizationUrl", developer.organizationUrl.orNull)
        checkKeys("$field.properties", keys)
    }
    contributors.get().forEachIndexed { index, person ->
        val field = "contributor[$index]"
        checkUrl("$field.url", person.url.orNull)
        checkUrl("$field.organizationUrl", person.organizationUrl.orNull)
        checkKeys("$field.properties", person.properties.keySet().get())
    }
}

private fun isAbsoluteUrl(value: String): Boolean {
    val uri = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return false
    }
    val http = uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)
    return uri.isAbsolute && (!http || uri.host != null)
}
