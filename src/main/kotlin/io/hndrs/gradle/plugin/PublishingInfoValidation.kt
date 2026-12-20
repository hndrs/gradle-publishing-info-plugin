package io.hndrs.gradle.plugin

import org.gradle.api.GradleException
import org.gradle.api.problems.ProblemGroup
import org.gradle.api.problems.ProblemId
import org.gradle.api.problems.Problems
import org.gradle.api.problems.Severity
import org.gradle.util.GradleVersion
import org.w3c.dom.DOMException
import java.net.URI
import java.net.URISyntaxException
import javax.xml.parsers.DocumentBuilderFactory

private val legacyProblemsApi = GradleVersion.current().baseVersion < GradleVersion.version("9.9.0")

internal enum class MetadataIssue(private val key: String, val title: String, val solution: String) {
    INVALID_URL("invalid-url", "Invalid URL", "Use an absolute URL such as https://example.org."),
    INVALID_YEAR("invalid-inception-year", "Invalid inception year", "Use a four-digit year such as 2021."),
    EMPTY_LICENSE("empty-license", "Empty license", "Add license details or remove the empty block."),
    EMPTY_DEVELOPER("empty-developer", "Empty developer", "Add developer details or remove the empty block."),
    INVALID_PROPERTY(
        "invalid-property-name", "Invalid XML property name",
        "Use an XML element name such as project.build.sourceEncoding."
    );

    @Suppress("DEPRECATION") // Gradle 9.0–9.8 require the original Problems API.
    fun id(problems: Problems): ProblemId =
        if (!legacyProblemsApi) {
            problems.groups.delivery.publishing.group("publishing-info").problemId(key)
        } else {
            ProblemId.create(key, title, ProblemGroup.create("publishing-info", "Publishing metadata"))
        }
}

internal data class MetadataProblem(val issue: MetadataIssue, val field: String) {
    val message get() = "${issue.title} in publishingInfo.$field"
}

internal fun reportMetadataProblems(issues: List<MetadataProblem>, problems: Problems) {
    val reporter = problems.reporter
    val (errors, warnings) = issues.partition { it.issue == MetadataIssue.INVALID_PROPERTY }
    for (warning in warnings) {
        reporter.report(warning.issue.id(problems)) {
            contextualLabel(warning.message)
            solution(warning.issue.solution)
        }
    }
    if (errors.isNotEmpty()) {
        val failures = errors.map { error ->
            reporter.create(error.issue.id(problems)) {
                // Earlier versions default to WARNING even for problems passed to throwing().
                @Suppress("DEPRECATION")
                if (legacyProblemsApi) severity(Severity.ERROR)
                contextualLabel(error.message)
                solution(error.issue.solution)
            }
        }
        throw reporter.throwing(GradleException(errors.joinToString("\n") { it.message }), failures)
    }
}

internal fun PublishingInfoExtension.validate(): List<MetadataProblem> = buildList {
    fun checkUrl(field: String, value: String?) {
        if (value == null) return
        val uri = try {
            URI(value)
        } catch (_: URISyntaxException) {
            null
        }
        if (uri == null || !uri.isAbsolute ||
            (uri.scheme.lowercase() in setOf("http", "https") && uri.host == null)
        ) {
            add(MetadataProblem(MetadataIssue.INVALID_URL, field))
        }
    }

    inceptionYear.orNull?.let {
        if (!it.matches(Regex("[0-9]{4}"))) add(MetadataProblem(MetadataIssue.INVALID_YEAR, "inceptionYear"))
    }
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

    // Maven property keys become unqualified XML element names in the generated POM.
    val document by lazy { DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument() }
    fun checkKeys(field: String, keys: Set<String>) {
        for (key in keys) {
            try {
                document.createElementNS(null, key)
            } catch (_: DOMException) {
                add(MetadataProblem(MetadataIssue.INVALID_PROPERTY, "$field[\"$key\"]"))
            }
        }
    }
    checkKeys("properties", properties.keySet().get())
    developers.get().forEachIndexed { index, developer ->
        val field = "developer[$index]"
        with(developer) {
            if (listOf(id, name, email, url, organization, organizationUrl, timezone).all { it.orNull.isNullOrBlank() }
                && roles.get().isEmpty() && properties.keySet().get().isEmpty()
            ) {
                add(MetadataProblem(MetadataIssue.EMPTY_DEVELOPER, field))
            }
            checkUrl("$field.url", url.orNull)
            checkUrl("$field.organizationUrl", organizationUrl.orNull)
            checkKeys("$field.properties", properties.keySet().get())
        }
    }
    contributors.get().forEachIndexed { index, person ->
        val field = "contributor[$index]"
        checkUrl("$field.url", person.url.orNull)
        checkUrl("$field.organizationUrl", person.organizationUrl.orNull)
        checkKeys("$field.properties", person.properties.keySet().get())
    }
}
