package io.hndrs.gradle.plugin

import org.gradle.api.Action
import org.gradle.api.model.ObjectFactory
import org.gradle.api.problems.Problems
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.publish.maven.MavenPomCiManagement
import org.gradle.api.publish.maven.MavenPomContributor
import org.gradle.api.publish.maven.MavenPomDeveloper
import org.gradle.api.publish.maven.MavenPomIssueManagement
import org.gradle.api.publish.maven.MavenPomLicense
import org.gradle.api.publish.maven.MavenPomMailingList
import org.gradle.api.publish.maven.MavenPomOrganization
import org.gradle.api.publish.maven.MavenPomScm
import javax.inject.Inject

abstract class PublishingInfoExtension @Inject constructor(private val objects: ObjectFactory) {

    // Gradle 9.0 cannot isolate a Problems service captured from settings in a project callback.
    @get:Inject
    internal abstract val problems: Problems

    abstract val name: Property<String>
    abstract val description: Property<String>
    abstract val url: Property<String>
    abstract val inceptionYear: Property<String>
    abstract val issueManagement: Property<MavenPomIssueManagement>
    abstract val ciManagement: Property<MavenPomCiManagement>
    abstract val mailingLists: ListProperty<MavenPomMailingList>
    abstract val organization: Property<MavenPomOrganization>
    abstract val scm: Property<MavenPomScm>
    abstract val licenses: ListProperty<MavenPomLicense>
    abstract val developers: ListProperty<MavenPomDeveloper>
    abstract val contributors: ListProperty<MavenPomContributor>
    abstract val properties: MapProperty<String, String>

    fun organization(action: Action<MavenPomOrganization>) = organization.configure(action)

    fun scm(action: Action<MavenPomScm>) = scm.configure(action)

    fun issueManagement(action: Action<MavenPomIssueManagement>) = issueManagement.configure(action)

    fun ciManagement(action: Action<MavenPomCiManagement>) = ciManagement.configure(action)

    private inline fun <reified T : Any> Property<T>.configure(action: Action<T>) {
        val entry = orNull ?: objects.newInstance(T::class.java)
        action.execute(entry)
        set(entry)
    }

    fun mailingList(action: Action<MavenPomMailingList>) {
        mailingLists.add(objects.newInstance(MavenPomMailingList::class.java).also(action::execute))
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
