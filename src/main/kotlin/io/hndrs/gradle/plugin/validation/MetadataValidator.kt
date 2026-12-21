package io.hndrs.gradle.plugin.validation

import org.gradle.api.problems.Severity
import org.gradle.api.publish.maven.MavenPomContributor
import org.gradle.api.publish.maven.MavenPomDeveloper
import org.gradle.api.publish.maven.MavenPomLicense
import org.gradle.api.publish.maven.MavenPomMailingList
import org.w3c.dom.DOMException
import java.net.URI
import java.net.URISyntaxException
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks shared or project-specific Maven POM metadata.
 *
 * Each check adds warnings or errors to [findings] so all fields can be checked
 * before [MetadataProblemCollector.report] reports the results to Gradle.
 */
internal class MetadataValidator(private val findings: MetadataProblemCollector) {
    // Maven property keys are XML element names. Use the JDK's Unicode-aware name checks.
    private val xml by lazy(LazyThreadSafetyMode.NONE) {
        DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().newDocument()
    }

    /** Records an error for each property key that cannot serve as an unqualified XML element name. */
    fun checkProperties(keys: Set<String>) {
        for (key in keys) {
            try {
                xml.createElementNS(null, key)
            } catch (_: DOMException) {
                findings.add(
                    key, "Invalid XML property name",
                    "Use an XML element name such as project.build.sourceEncoding.", Severity.ERROR
                )
            }
        }
    }

    /** Warns if a supplied inception [year] does not consist of exactly four ASCII digits. */
    fun checkYear(year: String?) {
        if (year == null) return
        if (year.length != 4 || year.any { it !in '0'..'9' }) {
            findings.add("inceptionYear", "Invalid inception year", "Use a four-digit year such as 2021.")
        }
    }

    /**
     * Warns if a supplied [value] is not an absolute URI or if an HTTP or HTTPS URL lacks a host.
     * Diagnostics identify [field] without exposing the configured [value].
     */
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
            findings.add(field, "Invalid URL", "Use an absolute URL such as https://example.org.")
        }
    }

    /** Checks archive URLs and warns about empty mailing lists. */
    fun checkMailingList(list: MavenPomMailingList) {
        val fields = with(list) { listOf(name, subscribe, unsubscribe, post, archive) }
        val archives = list.otherArchives.getOrElse(emptySet())
        if (fields.all { it.orNull.isNullOrBlank() } && archives.isEmpty()) {
            findings.add("mailingList", "Empty mailing list", "Add mailing list details or remove the empty block.")
        }
        checkUrl(list.archive.orNull, "archive")
        archives.forEach { checkUrl(it, "otherArchives") }
    }

    /** Checks the license URL and warns if all license fields are missing or blank. */
    fun checkLicense(license: MavenPomLicense) {
        val fields = with(license) { listOf(name, url, distribution, comments) }
        if (fields.all { it.orNull.isNullOrBlank() }) {
            findings.add("license", "Empty license", "Add license details or remove the empty block.")
        }
        checkUrl(license.url.orNull, "url")
    }

    /**
     * Checks the developer's property keys, personal URL and organization URL.
     * Warns about an empty entry only when it has no nonblank fields, roles or properties.
     */
    fun checkDeveloper(developer: MavenPomDeveloper) {
        val keys = developer.properties.keySet().getOrElse(emptySet())
        val fields = with(developer) { listOf(id, name, email, url, organization, organizationUrl, timezone) }
        if (fields.all { it.orNull.isNullOrBlank() } && developer.roles.orNull.isNullOrEmpty() && keys.isEmpty()) {
            findings.add("developer", "Empty developer", "Add developer details or remove the empty block.")
        }
        checkProperties(keys)
        checkUrl(developer.url.orNull, "url")
        checkUrl(developer.organizationUrl.orNull, "organizationUrl")
    }

    /** Checks contributor properties and URLs and warns about empty entries. */
    fun checkContributor(contributor: MavenPomContributor) {
        val keys = contributor.properties.keySet().getOrElse(emptySet())
        val fields = with(contributor) { listOf(name, email, url, organization, organizationUrl, timezone) }
        if (fields.all { it.orNull.isNullOrBlank() } && contributor.roles.orNull.isNullOrEmpty() && keys.isEmpty()) {
            findings.add("contributor", "Empty contributor", "Add contributor details or remove the empty block.")
        }
        checkProperties(keys)
        checkUrl(contributor.url.orNull, "url")
        checkUrl(contributor.organizationUrl.orNull, "organizationUrl")
    }
}
