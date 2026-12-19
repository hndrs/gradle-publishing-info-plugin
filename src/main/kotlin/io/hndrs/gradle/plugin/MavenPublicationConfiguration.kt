package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureMetadata(defaults: PublishingInfoExtension) {
    url.convention(defaults.url)
    inceptionYear.convention(defaults.inceptionYear)

    properties.putAll(defaults.properties)

    defaults.issueManagement.orNull?.let { issues ->
        issueManagement {
            system.convention(issues.system)
            url.convention(issues.url)
        }
    }
    defaults.ciManagement.orNull?.let { ci ->
        ciManagement {
            system.convention(ci.system)
            url.convention(ci.url)
        }
    }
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
    defaults.organization.orNull?.let { org ->
        organization {
            name.convention(org.name)
            url.convention(org.url)
        }
    }
    defaults.scm.orNull?.let { source ->
        scm {
            connection.convention(source.connection)
            developerConnection.convention(source.developerConnection)
            url.convention(source.url)
            tag.convention(source.tag)
        }
    }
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
