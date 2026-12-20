package io.hndrs.gradle.plugin

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.problems.Problems
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import javax.inject.Inject

class PublishingInfoPlugin @Inject constructor(private val problems: Problems) : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val defaults = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            reportMetadataProblems(defaults.validate(), problems)
        }
        settings.gradle.lifecycle.beforeProject {
            configurePublishingInfo(defaults)
        }
    }
}

internal fun Project.configurePublishingInfo(defaults: PublishingInfoExtension) {
    val projectName = name
    val projectDescription = providers.provider { description }
    pluginManager.withPlugin("maven-publish") {
        extensions.getByType(PublishingExtension::class.java).publications
            .withType(MavenPublication::class.java).configureEach {
                pom.name.convention(defaults.name.orElse(projectName))
                pom.description.convention(defaults.description.orElse(projectDescription))
                pom.configureMetadata(defaults)
            }
    }
}
