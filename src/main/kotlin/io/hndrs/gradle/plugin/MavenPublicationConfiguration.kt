package io.hndrs.gradle.plugin

import org.gradle.api.provider.Provider
import org.gradle.api.publish.maven.MavenPom

internal fun MavenPom.configureMetadata(info: PublishingInfoExtension, shared: PublishingInfoExtension?) {
    name.convention(info.name.withFallback(shared?.name))
    description.convention(info.description.withFallback(shared?.description))
    url.convention(info.url.withFallback(shared?.url))
    inceptionYear.convention(info.inceptionYear.withFallback(shared?.inceptionYear))

    (info.organization.orNull ?: shared?.organization?.orNull)?.let { org ->
        organization {
            name.convention(org.name)
            url.convention(org.url)
        }
    }
    (info.scm.orNull ?: shared?.scm?.orNull)?.let { source ->
        scm {
            connection.convention(source.connection)
            url.convention(source.url)
        }
    }
    (info.license.orNull ?: shared?.license?.orNull)?.let { entry ->
        licenses {
            license {
                name.set(entry.name)
                url.set(entry.url)
            }
        }
    }
    developers {
        for (person in shared?.developers?.get().orEmpty() + info.developers.get()) {
            developer {
                id.set(person.id)
                name.set(person.name)
                email.set(person.email)
            }
        }
    }
    contributors {
        for (person in shared?.contributers?.get().orEmpty() + info.contributers.get()) {
            contributor {
                name.set(person.name)
                email.set(person.email)
                url.set(person.url)
            }
        }
    }
}

private fun <T : Any> Provider<T>.withFallback(
    fallback: Provider<T>?
) = if (fallback == null) this else orElse(fallback)
