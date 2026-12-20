package io.hndrs.gradle.plugin.validation

import io.hndrs.gradle.plugin.PublishingInfoExtension
import org.gradle.api.logging.Logging
import org.gradle.api.problems.Problems

private val log = Logging.getLogger(MetadataValidator::class.java)

internal fun PublishingInfoExtension.validate(problems: Problems) {
    val inceptionYear = this.inceptionYear.orNull
    val url = this.url.orNull
    val organization = this.organization.orNull
    val scm = this.scm.orNull
    val issueManagement = this.issueManagement.orNull
    val ciManagement = this.ciManagement.orNull
    val mailingLists = this.mailingLists.get()
    val licenses = this.licenses.get()
    val developers = this.developers.get()
    val contributors = this.contributors.get()
    val propertyKeys = properties.keySet().get()

    val findings = MetadataProblemCollector(problems)
    with(MetadataValidator(findings)) {
        checkYear(inceptionYear)
        checkProperties(propertyKeys)
        checkUrl(url, "url")
        checkUrl(organization?.url?.orNull, "url")
        checkUrl(scm?.url?.orNull, "url")
        checkUrl(issueManagement?.url?.orNull, "url")
        checkUrl(ciManagement?.url?.orNull, "url")

        mailingLists.forEach(::checkMailingList)
        licenses.forEach(::checkLicense)
        developers.forEach(::checkDeveloper)
        contributors.forEach(::checkContributor)
    }
    if (log.isDebugEnabled) {
        val sections = listOfNotNull(
            "inceptionYear".takeIf { inceptionYear != null },
            "url".takeIf { url != null },
            "organization".takeIf { organization != null },
            "scm".takeIf { scm != null },
            "issueManagement".takeIf { issueManagement != null },
            "ciManagement".takeIf { ciManagement != null }
        )
        log.debug(
            "[publishing-info] Shared metadata: sections=$sections, licenses=${licenses.size}, " +
                "developers=${developers.size}, contributors=${contributors.size}, " +
                "mailingLists=${mailingLists.size}, properties=${propertyKeys.size}"
        )
    }
    findings.report()
}
