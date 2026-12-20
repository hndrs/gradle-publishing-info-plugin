package io.hndrs.gradle.plugin

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

/**
 * Fills missing project sections from [shared] after project imports and validation.
 *
 * Organization, SCM, issue management and CI inherit individual fields. For example,
 * a project can change the organization name and still inherit its URL.
 *
 * Each list inherits as a whole. A project list replaces the shared list, even when
 * explicitly empty. Entries declared directly on a publication are handled separately.
 */
internal fun PublishingInfoExtension.inheritSections(shared: PublishingInfoExtension) {
    licenses.inherit(shared.licenses)
    developers.inherit(shared.developers)
    contributors.inherit(shared.contributors)
    mailingLists.inherit(shared.mailingLists)

    organization.inherit(shared.organization) {
        name.convention(it.name)
        url.convention(it.url)
    }
    scm.inherit(shared.scm) {
        // Keep project repository shortcuts ahead of settings defaults.
        if (!connection.isPresent) connection.convention(it.connection)
        if (!developerConnection.isPresent) developerConnection.convention(it.developerConnection)
        if (!url.isPresent) url.convention(it.url)
        tag.convention(it.tag)
    }
    issueManagement.inherit(shared.issueManagement) {
        system.convention(it.system)
        url.convention(it.url)
    }
    ciManagement.inherit(shared.ciManagement) {
        system.convention(it.system)
        url.convention(it.url)
    }
}

// Gradle supplies an empty convention by default. Keep nonempty project conventions,
// and let Gradle preserve explicit values (including empty()) over the shared fallback.
private fun <T : Any> ListProperty<T>.inherit(shared: ListProperty<T>) {
    if (get().isEmpty()) convention(shared)
}

private fun <T : Any> Property<T>.inherit(shared: Property<T>, merge: T.(T) -> Unit) {
    val local = orNull
    if (local == null) {
        convention(shared)
    } else {
        shared.orNull?.let { local.merge(it) }
    }
}
