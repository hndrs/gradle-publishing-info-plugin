package io.hndrs.gradle.plugin

import org.gradle.api.provider.Property

internal fun PublishingInfoExtension.inheritSections(defaults: PublishingInfoExtension) {
    licenses.convention(defaults.licenses)
    developers.convention(defaults.developers)
    contributors.convention(defaults.contributors)
    mailingLists.convention(defaults.mailingLists)

    organization.inherit(defaults.organization) {
        name.convention(it.name)
        url.convention(it.url)
    }
    scm.inherit(defaults.scm) {
        connection.convention(it.connection)
        developerConnection.convention(it.developerConnection)
        url.convention(it.url)
        tag.convention(it.tag)
    }
    issueManagement.inherit(defaults.issueManagement) {
        system.convention(it.system)
        url.convention(it.url)
    }
    ciManagement.inherit(defaults.ciManagement) {
        system.convention(it.system)
        url.convention(it.url)
    }
}

private fun <T : Any> Property<T>.inherit(defaults: Property<T>, merge: T.(T) -> Unit) {
    val local = orNull
    if (local == null) {
        convention(defaults)
    } else {
        defaults.orNull?.let { local.merge(it) }
    }
}
