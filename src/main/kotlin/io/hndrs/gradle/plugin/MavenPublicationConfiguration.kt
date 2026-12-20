package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureIssueManagement(metadata: PublishingInfoExtension) {
    val issues = metadata.issueManagement.orNull ?: return

    issueManagement {
        system.convention(issues.system)
        url.convention(issues.url)
    }
}

internal fun MavenPom.configureCiManagement(metadata: PublishingInfoExtension) {
    val ci = metadata.ciManagement.orNull ?: return

    ciManagement {
        system.convention(ci.system)
        url.convention(ci.url)
    }
}

internal fun MavenPom.configureMailingLists(metadata: PublishingInfoExtension) {
    mailingLists {
        for (entry in metadata.mailingLists.get()) {
            mailingList {
                name.set(entry.name)
                subscribe.set(entry.subscribe)
                unsubscribe.set(entry.unsubscribe)
                post.set(entry.post)
                archive.set(entry.archive)
                otherArchives.set(entry.otherArchives)
            }
        }
    }
}

internal fun MavenPom.configureOrganization(metadata: PublishingInfoExtension) {
    val org = metadata.organization.orNull ?: return

    organization {
        name.convention(org.name)
        url.convention(org.url)
    }
}

internal fun MavenPom.configureScm(metadata: PublishingInfoExtension) {
    val source = metadata.scm.orNull ?: return

    scm {
        connection.convention(source.connection)
        developerConnection.convention(source.developerConnection)
        url.convention(source.url)
        tag.convention(source.tag)
    }
}

internal fun MavenPom.configureLicenses(metadata: PublishingInfoExtension) {
    val entries = metadata.licenses.get()
    val discovered = entries.singleOrNull() as? DiscoveredLicense
    if (discovered != null) {
        useLicenseFallback(discovered)
        return
    }
    licenses {
        for (entry in entries) {
            license {
                name.set(entry.name)
                url.set(entry.url)
                distribution.set(entry.distribution)
                comments.set(entry.comments)
            }
        }
    }
}

internal fun MavenPom.configureDevelopers(metadata: PublishingInfoExtension) {
    developers {
        for (person in metadata.developers.get()) {
            developer {
                id.set(person.id)
                name.set(person.name)
                email.set(person.email)
                url.set(person.url)
                organization.set(person.organization)
                organizationUrl.set(person.organizationUrl)
                roles.set(person.roles)
                timezone.set(person.timezone)
                properties.set(person.properties)
            }
        }
    }
}

internal fun MavenPom.configureContributors(metadata: PublishingInfoExtension) {
    contributors {
        for (person in metadata.contributors.get()) {
            contributor {
                name.set(person.name)
                email.set(person.email)
                url.set(person.url)
                organization.set(person.organization)
                organizationUrl.set(person.organizationUrl)
                roles.set(person.roles)
                timezone.set(person.timezone)
                properties.set(person.properties)
            }
        }
    }
}
