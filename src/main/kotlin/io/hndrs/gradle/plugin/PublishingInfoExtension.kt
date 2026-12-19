package io.hndrs.gradle.plugin

import org.gradle.api.Action
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.publish.maven.MavenPomContributor
import org.gradle.api.publish.maven.MavenPomDeveloper
import org.gradle.api.publish.maven.MavenPomLicense
import org.gradle.api.publish.maven.MavenPomOrganization
import org.gradle.api.publish.maven.MavenPomScm
import javax.inject.Inject

abstract class PublishingInfoExtension @Inject constructor(private val objects: ObjectFactory) {
    abstract val name: Property<String>
    abstract val description: Property<String>
    abstract val url: Property<String>
    abstract val inceptionYear: Property<String>

    abstract val organization: Property<MavenPomOrganization>
    abstract val scm: Property<MavenPomScm>
    abstract val licenses: ListProperty<MavenPomLicense>
    abstract val developers: ListProperty<MavenPomDeveloper>
    abstract val contributors: ListProperty<MavenPomContributor>

    fun organization(action: Action<MavenPomOrganization>) {
        val entry = organization.orNull ?: objects.newInstance(MavenPomOrganization::class.java)
        action.execute(entry)
        organization.set(entry)
    }

    fun scm(action: Action<MavenPomScm>) {
        val entry = scm.orNull ?: objects.newInstance(MavenPomScm::class.java)
        action.execute(entry)
        scm.set(entry)
    }

    fun license(action: Action<MavenPomLicense>) {
        licenses.add(objects.newInstance(MavenPomLicense::class.java).also(action::execute))
    }

    fun developer(action: Action<MavenPomDeveloper>) {
        developers.add(objects.newInstance(MavenPomDeveloper::class.java).also(action::execute))
    }

    fun contributor(action: Action<MavenPomContributor>) {
        contributors.add(objects.newInstance(MavenPomContributor::class.java).also(action::execute))
    }
}
