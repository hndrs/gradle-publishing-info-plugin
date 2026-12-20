package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.imports.MetadataSource
import io.hndrs.gradle.plugin.imports.RemoteMetadata
import org.gradle.api.Action
import org.gradle.api.model.ObjectFactory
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
import java.io.File
import java.net.URI
import javax.inject.Inject

abstract class PublishingInfoExtension @Inject constructor(private val objects: ObjectFactory) {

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

    internal val imports = mutableListOf<MetadataSource>()

    /** Import defaults from a JSON file. Explicit DSL values always win. */
    fun from(file: File) {
        imports += MetadataSource(file.toURI())
    }

    /** Import JSON from a URL. HTTPS is required unless explicitly disabled. */
    @JvmOverloads
    fun from(uri: URI, configure: Action<RemoteMetadata> = Action {}) {
        imports += MetadataSource(uri, RemoteMetadata().also(configure::execute))
    }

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
