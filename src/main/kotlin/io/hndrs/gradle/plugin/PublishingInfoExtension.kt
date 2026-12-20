package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.imports.MetadataFormat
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

    internal var hasValidationWarnings = false
    internal val imports = mutableListOf<MetadataSource>()
    internal val shortcutErrors = mutableSetOf<ShortcutError>()

    /** Import JSON defaults from a local file. Explicit DSL values always win. */
    fun fromJson(file: File) = fromJson(file.toURI())

    /** Import JSON from a URL, including endpoints without a file extension. */
    @JvmOverloads
    fun fromJson(uri: URI, configure: Action<RemoteMetadata> = Action {}) {
        imports += MetadataSource(uri, MetadataFormat.JSON, RemoteMetadata().also(configure::execute))
    }

    /** Import YAML defaults using the same metadata schema as [fromJson]. */
    fun fromYaml(file: File) = fromYaml(file.toURI())

    /** Import YAML from a URL, including endpoints without a file extension. */
    @JvmOverloads
    fun fromYaml(uri: URI, configure: Action<RemoteMetadata> = Action {}) {
        imports += MetadataSource(uri, MetadataFormat.YAML, RemoteMetadata().also(configure::execute))
    }

    /** Default the homepage and Git SCM fields from a GitHub owner/repository path. */
    fun github(path: String) = repository("github.com", path)

    /** Default the homepage and Git SCM fields from a GitLab project path, including subgroups. */
    fun gitlab(path: String) = repository("gitlab.com", path, subgroups = true)

    /** Default the homepage and Git SCM fields from a Bitbucket Cloud workspace/repository path. */
    fun bitbucket(path: String) = repository("bitbucket.org", path)

    /** Set the organization name and keep any existing or inherited URL when [url] is omitted. */
    @JvmOverloads
    fun organization(name: String, url: String? = null) = organization(name, url) {}

    @JvmOverloads
    fun organization(name: String, url: String? = null, configure: Action<MavenPomOrganization>) = organization {
        this.name.set(name)
        if (url != null) this.url.set(url)
        configure.execute(this)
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

    /** Append a license using a single active SPDX identifier from the bundled list. */
    @JvmOverloads
    fun license(spdxId: String, configure: Action<MavenPomLicense> = Action {}) {
        val licenseName = spdxLicenseName(spdxId)
        if (licenseName == null) {
            shortcutErrors += ShortcutError(
                "license", "Invalid SPDX license ID",
                "Use an active SPDX license ID such as 'MIT' or 'Apache-2.0', or license { } for custom licenses."
            )
            return
        }
        license {
            name.set(licenseName)
            url.set("https://spdx.org/licenses/$spdxId.html")
            configure.execute(this)
        }
    }

    fun license(action: Action<MavenPomLicense>) {
        licenses.add(objects.newInstance(MavenPomLicense::class.java).also(action::execute))
    }

    @JvmOverloads
    fun developer(name: String, email: String? = null, id: String? = null) = developer(name, email, id) {}

    /** Apply [configure] to the same developer after setting the supplied fields. */
    @JvmOverloads
    fun developer(
        name: String,
        email: String? = null,
        id: String? = null,
        configure: Action<MavenPomDeveloper>
    ) = developer {
        this.name.set(name)
        this.email.set(email)
        this.id.set(id)
        configure.execute(this)
    }

    fun developer(action: Action<MavenPomDeveloper>) {
        developers.add(objects.newInstance(MavenPomDeveloper::class.java).also(action::execute))
    }

    @JvmOverloads
    fun contributor(name: String, email: String? = null) = contributor(name, email) {}

    /** Apply [configure] to the same contributor after setting the supplied fields. */
    @JvmOverloads
    fun contributor(name: String, email: String? = null, configure: Action<MavenPomContributor>) = contributor {
        this.name.set(name)
        this.email.set(email)
        configure.execute(this)
    }

    fun contributor(action: Action<MavenPomContributor>) {
        contributors.add(objects.newInstance(MavenPomContributor::class.java).also(action::execute))
    }
}
