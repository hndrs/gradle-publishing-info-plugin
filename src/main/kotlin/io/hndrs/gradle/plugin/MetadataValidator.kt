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
    val message get() = "$title ($field)"
}

internal class MetadataValidator {
    val problems = mutableListOf<MetadataProblem>()

    // Maven property keys are XML element names. Use the JDK's Unicode-aware name checks.
    private val xml by lazy(LazyThreadSafetyMode.NONE) {
        DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument()
    }

    fun checkProperties(keys: Set<String>) {
        for (key in keys) {
            try {
                xml.createElementNS(null, key)
            } catch (_: DOMException) {
                problems += MetadataProblem(
                    key, "Invalid XML property name",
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

    fun checkUrl(value: String?, field: String) {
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

    fun checkMailingList(list: MavenPomMailingList) {
        checkUrl(list.archive.orNull, "archive")
        list.otherArchives.get().forEach { checkUrl(it, "otherArchives") }
    }

    fun checkLicense(license: MavenPomLicense) {
        val fields = with(license) { listOf(name, url, distribution, comments) }
        if (fields.all { it.orNull.isNullOrBlank() }) {
            problems += MetadataProblem("license", "Empty license", "Add license details or remove the empty block.")
        }
        checkUrl(license.url.orNull, "url")
    }

    fun checkDeveloper(developer: MavenPomDeveloper) {
        val keys = developer.properties.keySet().get()
        val fields = with(developer) { listOf(id, name, email, url, organization, organizationUrl, timezone) }
        if (fields.all { it.orNull.isNullOrBlank() } && developer.roles.get().isEmpty() && keys.isEmpty()) {
            problems += MetadataProblem("developer", "Empty developer", "Add developer details or remove the empty block.")
        }
        checkProperties(keys)
        checkUrl(developer.url.orNull, "url")
        checkUrl(developer.organizationUrl.orNull, "organizationUrl")
    }

    fun checkContributor(contributor: MavenPomContributor) {
        checkProperties(contributor.properties.keySet().get())
        checkUrl(contributor.url.orNull, "url")
        checkUrl(contributor.organizationUrl.orNull, "organizationUrl")
    }
}
