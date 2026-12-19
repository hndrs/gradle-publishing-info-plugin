package io.hndrs.gradle.plugin

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

abstract class PublishingInfoExtension {
    internal var sharedDefaults: PublishingInfoExtension? = null

    /** Opt in to the shared metadata declared in settings. */
    abstract val applyFromRoot: Property<Boolean>
    abstract val name: Property<String>
    abstract val description: Property<String>
    abstract val url: Property<String>
    abstract val inceptionYear: Property<String>
    abstract val organization: Property<Organization>
    abstract val scm: Property<Scm>
    abstract val developers: ListProperty<Developer>
    abstract val contributers: ListProperty<Contributor>
    abstract val license: Property<License>

    init {
        applyFromRoot.convention(false)
    }
}
