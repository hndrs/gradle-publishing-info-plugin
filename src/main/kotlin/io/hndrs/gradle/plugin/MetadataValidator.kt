package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPomContributor
import org.gradle.api.publish.maven.MavenPomDeveloper
import org.gradle.api.publish.maven.MavenPomLicense
import org.gradle.api.publish.maven.MavenPomMailingList
import org.w3c.dom.DOMException
import java.net.URI
import java.net.URISyntaxException
import javax.xml.parsers.DocumentBuilderFactory

internal data class MetadataProblem(
    val field: String,
    val title: String,
    val solution: String,
    val isError: Boolean = false
) {
    val message get() = "$title in publishingInfo.$field"
}

internal class MetadataValidator {
    val problems = mutableListOf<MetadataProblem>()

    // Maven property keys are XML element names. Use the JDK's Unicode-aware name checks.
    private val xml by lazy(LazyThreadSafetyMode.NONE) {
        DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument()
    }

    fun checkProperties(field: String, keys: Set<String>) {
        for (key in keys) {
            try {
                xml.createElementNS(null, key)
            } catch (_: DOMException) {
                problems += MetadataProblem(
                    "$field[\"$key\"]", "Invalid XML property name",
                    "Use an XML element name such as project.build.sourceEncoding.", isError = true
                )
            }
        }
    }

    fun checkYear(year: String?) {
        if (year == null) return
        if (year.length != 4 || year.any { it !in '0'..'9' }) {
            problems += MetadataProblem("inceptionYear", "Invalid inception year", "Use a four-digit year such as 2021.")
        }
    }

    fun checkUrl(field: String, value: String?) {
        if (value == null) return
        val uri = try {
            URI(value)
        } catch (_: URISyntaxException) {
            null
        }
        val valid = when (uri?.scheme?.lowercase()) {
            null -> false
            "http", "https" -> uri.host != null
            else -> true
        }
        if (!valid) {
            problems += MetadataProblem(field, "Invalid URL", "Use an absolute URL such as https://example.org.")
        }
    }

    fun checkMailingList(index: Int, list: MavenPomMailingList) {
        checkUrl("mailingList[$index].archive", list.archive.orNull)
        list.otherArchives.get().forEachIndexed { archive, url ->
            checkUrl("mailingList[$index].otherArchives[$archive]", url)
        }
    }

    fun checkLicense(index: Int, license: MavenPomLicense) {
        val field = "license[$index]"
        val fields = with(license) { listOf(name, url, distribution, comments) }
        if (fields.all { it.orNull.isNullOrBlank() }) {
            problems += MetadataProblem(field, "Empty license", "Add license details or remove the empty block.")
        }
        checkUrl("$field.url", license.url.orNull)
    }

    fun checkDeveloper(index: Int, developer: MavenPomDeveloper) {
        val field = "developer[$index]"
        val keys = developer.properties.keySet().get()
        val fields = with(developer) { listOf(id, name, email, url, organization, organizationUrl, timezone) }
        if (fields.all { it.orNull.isNullOrBlank() } && developer.roles.get().isEmpty() && keys.isEmpty()) {
            problems += MetadataProblem(field, "Empty developer", "Add developer details or remove the empty block.")
        }
        checkProperties("$field.properties", keys)
        checkUrl("$field.url", developer.url.orNull)
        checkUrl("$field.organizationUrl", developer.organizationUrl.orNull)
    }

    fun checkContributor(index: Int, contributor: MavenPomContributor) {
        val field = "contributor[$index]"
        checkProperties("$field.properties", contributor.properties.keySet().get())
        checkUrl("$field.url", contributor.url.orNull)
        checkUrl("$field.organizationUrl", contributor.organizationUrl.orNull)
    }
}
