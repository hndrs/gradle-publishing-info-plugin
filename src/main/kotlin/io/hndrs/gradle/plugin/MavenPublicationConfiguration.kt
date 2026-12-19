package io.hndrs.gradle.plugin

import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureMetadata(defaults: PublishingInfoExtension) {
    url.convention(defaults.url)
    inceptionYear.convention(defaults.inceptionYear)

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
