package io.hndrs.gradle.plugin.validation

import io.hndrs.gradle.plugin.PublishingInfoExtension

internal fun PublishingInfoExtension.validate(findings: MetadataProblemCollector) {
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
    findings.report()
}
