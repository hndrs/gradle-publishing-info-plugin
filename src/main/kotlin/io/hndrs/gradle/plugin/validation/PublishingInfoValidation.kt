package io.hndrs.gradle.plugin.validation

import io.hndrs.gradle.plugin.PublishingInfoExtension
import org.gradle.api.problems.Severity

internal fun PublishingInfoExtension.validate(findings: MetadataProblemCollector) {
    for (error in shortcutErrors) {
        findings.add(error.field, error.title, error.solution, Severity.ERROR)
    }
    with(MetadataValidator(findings)) {
        checkYear(inceptionYear.orNull)
        checkProperties(properties.keySet().get())
        checkUrl(url.orNull, "url")
        checkUrl(organization.orNull?.url?.orNull, "url")
        checkUrl(scm.orNull?.url?.orNull, "url")
        checkUrl(issueManagement.orNull?.url?.orNull, "url")
        checkUrl(ciManagement.orNull?.url?.orNull, "url")

        mailingLists.get().forEach(::checkMailingList)
        licenses.get().forEach(::checkLicense)
        developers.get().forEach(::checkDeveloper)
        contributors.get().forEach(::checkContributor)
    }
    hasValidationWarnings = findings.report()
}
