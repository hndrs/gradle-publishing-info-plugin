package io.hndrs.gradle.plugin

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider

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
        name.inherit(it.name)
        url.inherit(it.url)
    }
    scm.inherit(shared.scm) {
        connection.inherit(it.connection)
        developerConnection.inherit(it.developerConnection)
        url.inherit(it.url)
        tag.inherit(it.tag)
    }
    issueManagement.inherit(shared.issueManagement) {
        system.inherit(it.system)
        url.inherit(it.url)
    }
    ciManagement.inherit(shared.ciManagement) {
        system.inherit(it.system)
        url.inherit(it.url)
    }
}

/** Fill a missing field without replacing a convention supplied by the more specific scope. */
internal fun Property<String>.inherit(defaultValue: Provider<String>) {
    if (!isPresent) unset().convention(defaultValue)
}

// Gradle supplies an empty convention by default. Keep nonempty project conventions,
// and let Gradle preserve explicit values (including empty()) over the shared fallback.
private fun <T : Any> ListProperty<T>.inherit(shared: ListProperty<T>) {
    if (get().isEmpty()) convention(shared)
}

private fun <T : Any> Property<T>.inherit(shared: Property<T>, merge: T.(T) -> Unit) {
    val local = orNull
    if (local == null) {
        unset().convention(shared)
    } else {
        shared.orNull?.let { local.merge(it) }
    }
}
