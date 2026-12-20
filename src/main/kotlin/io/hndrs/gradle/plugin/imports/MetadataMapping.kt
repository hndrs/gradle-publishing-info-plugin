package io.hndrs.gradle.plugin.imports

import io.hndrs.gradle.plugin.PublishingInfoExtension
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.publish.maven.MavenPomContributor
import org.gradle.api.publish.maven.MavenPomDeveloper
import org.gradle.api.publish.maven.MavenPomLicense
import org.gradle.api.publish.maven.MavenPomMailingList

/**
 * Fills gaps in one settings or project DSL block. Reading [documents] in reverse
 * gives later imports priority while preserving explicit DSL values.
 *
 * A null field leaves earlier values available. Properties merge by key, and the
 * last non-null list wins in full, including an empty list.
 */
internal fun PublishingInfoExtension.applyImports(documents: List<MetadataDocument>, objects: ObjectFactory) {
    for (document in documents.asReversed()) {
        name.fallback(document.name)
        description.fallback(document.description)
        url.fallback(document.url)
        inceptionYear.fallback(document.inceptionYear)
        document.organization?.let {
            organization {
                name.fallback(it.name)
                url.fallback(it.url)
            }
        }
        document.scm?.let {
            scm {
                connection.fallback(it.connection)
                developerConnection.fallback(it.developerConnection)
                url.fallback(it.url)
                tag.fallback(it.tag)
            }
        }
        document.issueManagement?.let {
            issueManagement {
                system.fallback(it.system)
                url.fallback(it.url)
            }
        }
        document.ciManagement?.let {
            ciManagement {
                system.fallback(it.system)
                url.fallback(it.url)
            }
        }
        if (document.properties.isNotEmpty()) properties.set(document.properties + properties.get())
    }

    val sources = documents.asReversed()
    licenses.fallback(sources.firstNotNullOfOrNull { it.licenses }) {
        objects.newInstance(MavenPomLicense::class.java).apply {
            name.set(it.name)
            url.set(it.url)
            distribution.set(it.distribution)
            comments.set(it.comments)
        }
    }
    mailingLists.fallback(sources.firstNotNullOfOrNull { it.mailingLists }) {
        objects.newInstance(MavenPomMailingList::class.java).apply {
            name.set(it.name)
            subscribe.set(it.subscribe)
            unsubscribe.set(it.unsubscribe)
            post.set(it.post)
            archive.set(it.archive)
            otherArchives.set(it.otherArchives)
        }
    }
    developers.fallback(sources.firstNotNullOfOrNull { it.developers }) {
        objects.newInstance(MavenPomDeveloper::class.java).apply {
            id.set(it.id)
            name.set(it.name)
            email.set(it.email)
            url.set(it.url)
            organization.set(it.organization)
            organizationUrl.set(it.organizationUrl)
            timezone.set(it.timezone)
            roles.set(it.roles)
            properties.set(it.properties)
        }
    }
    contributors.fallback(sources.firstNotNullOfOrNull { it.contributors }) {
        objects.newInstance(MavenPomContributor::class.java).apply {
            name.set(it.name)
            email.set(it.email)
            url.set(it.url)
            organization.set(it.organization)
            organizationUrl.set(it.organizationUrl)
            timezone.set(it.timezone)
            roles.set(it.roles)
            properties.set(it.properties)
        }
    }
}

private fun Property<String>.fallback(value: String?) {
    if (value != null && !isPresent) set(value)
}

private fun <T : Any, D> ListProperty<T>.fallback(entries: List<D>?, create: (D) -> T) {
    if (entries == null || get().isNotEmpty()) return
    convention(entries.map(create))
    // Make the winning list explicit before inheritSections replaces the convention.
    set(get())
}
