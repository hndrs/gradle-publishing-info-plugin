package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureIssueManagement(defaults: PublishingInfoExtension) {
    val issues = defaults.issueManagement.orNull ?: return

    issueManagement {
        system.convention(issues.system)
        url.convention(issues.url)
    }
}

internal fun MavenPom.configureCiManagement(defaults: PublishingInfoExtension) {
    val ci = defaults.ciManagement.orNull ?: return

    ciManagement {
        system.convention(ci.system)
        url.convention(ci.url)
    }
}

internal fun MavenPom.configureMailingLists(defaults: PublishingInfoExtension) {
    mailingLists {
        for (entry in defaults.mailingLists.get()) {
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

internal fun MavenPom.configureOrganization(defaults: PublishingInfoExtension) {
    val org = defaults.organization.orNull ?: return

    organization {
        name.convention(org.name)
        url.convention(org.url)
    }
}

internal fun MavenPom.configureScm(defaults: PublishingInfoExtension) {
    val source = defaults.scm.orNull ?: return

    scm {
        connection.convention(source.connection)
        developerConnection.convention(source.developerConnection)
        url.convention(source.url)
        tag.convention(source.tag)
    }
}

internal fun MavenPom.configureLicenses(defaults: PublishingInfoExtension) {
    licenses {
        for (entry in defaults.licenses.get()) {
            license {
                name.set(entry.name)
                url.set(entry.url)
                distribution.set(entry.distribution)
                comments.set(entry.comments)
            }
        }
    }
}

internal fun MavenPom.configureDevelopers(defaults: PublishingInfoExtension) {
    developers {
        for (person in defaults.developers.get()) {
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

internal fun MavenPom.configureContributors(defaults: PublishingInfoExtension) {
    contributors {
        for (person in defaults.contributors.get()) {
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
