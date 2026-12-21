package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureIssueManagement(metadata: PublishingInfoExtension) {
    val issues = metadata.issueManagement.orNull ?: return

    issueManagement {
        system.inherit(issues.system)
        url.inherit(issues.url)
    }
}

internal fun MavenPom.configureCiManagement(metadata: PublishingInfoExtension) {
    val ci = metadata.ciManagement.orNull ?: return

    ciManagement {
        system.inherit(ci.system)
        url.inherit(ci.url)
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
                otherArchives.set(entry.otherArchives.getOrElse(emptySet()))
            }
        }
    }
}

internal fun MavenPom.configureOrganization(metadata: PublishingInfoExtension) {
    val org = metadata.organization.orNull ?: return

    organization {
        name.inherit(org.name)
        url.inherit(org.url)
    }
}

internal fun MavenPom.configureScm(metadata: PublishingInfoExtension) {
    val source = metadata.scm.orNull ?: return

    scm {
        connection.inherit(source.connection)
        developerConnection.inherit(source.developerConnection)
        url.inherit(source.url)
        tag.inherit(source.tag)
    }
}

internal fun MavenPom.configureLicenses(metadata: PublishingInfoExtension) {
    licenses {
        for (entry in metadata.licenses.get()) {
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
                roles.set(person.roles.getOrElse(emptySet()))
                timezone.set(person.timezone)
                properties.set(person.properties.getOrElse(emptyMap()))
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
                roles.set(person.roles.getOrElse(emptySet()))
                timezone.set(person.timezone)
                properties.set(person.properties.getOrElse(emptyMap()))
            }
        }
    }
}
