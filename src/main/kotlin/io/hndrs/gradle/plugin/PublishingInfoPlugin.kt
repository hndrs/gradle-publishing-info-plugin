package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.validation.validate
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.logging.Logging
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

private val log = Logging.getLogger(PublishingInfoPlugin::class.java)

/**
 * Registers `publishingInfo` in settings and in each project that applies `maven-publish`.
 *
 * Validates settings once and project overrides after each project is evaluated.
 * Explicit POM values remain under the control of the publication.
 */
class PublishingInfoPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val extension = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            log.info("[publishing-info] Configuring shared Maven publishing metadata")
            extension.validate()
            if (log.isDebugEnabled) {
                log.debug("[publishing-info] {}", extension.metadataSummary())
            }
        }
        settings.gradle.lifecycle.beforeProject {
            configurePublishingInfo(extension)
        }
        settings.gradle.lifecycle.afterProject {
            val overrides = extensions.findByType(PublishingInfoExtension::class.java) ?: return@afterProject
            overrides.validate()
            configurePomSections(extension, overrides)
        }
    }
}

private val Project.mavenPublications
    get() = extensions.getByType(PublishingExtension::class.java).publications
        .withType(MavenPublication::class.java)

internal fun Project.configurePublishingInfo(defaults: PublishingInfoExtension) {
    val projectName = name
    val projectDescription = providers.provider { description }
    pluginManager.withPlugin("maven-publish") {
        val overrides = extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        mavenPublications.configureEach {
            pom.name.convention(overrides.name.orElse(defaults.name).orElse(projectName))
            pom.description.convention(overrides.description.orElse(defaults.description).orElse(projectDescription))
            pom.url.convention(overrides.url.orElse(defaults.url))
            pom.inceptionYear.convention(overrides.inceptionYear.orElse(defaults.inceptionYear))
            pom.properties.putAll(defaults.properties)
            pom.properties.putAll(overrides.properties)
        }
    }
}

// Maven's collection DSL adds entries eagerly. Wait until the project has declared its replacements.
internal fun Project.configurePomSections(defaults: PublishingInfoExtension, overrides: PublishingInfoExtension) {
    overrides.inheritSections(defaults)
    val projectPath = path
    mavenPublications.configureEach {
        pom.configureIssueManagement(overrides)
        pom.configureCiManagement(overrides)
        pom.configureMailingLists(overrides)
        pom.configureOrganization(overrides)
        pom.configureScm(overrides)
        pom.configureLicenses(overrides)
        pom.configureDevelopers(overrides)
        pom.configureContributors(overrides)
        log.info("[publishing-info] Configured publication '{}' in project '{}'", name, projectPath)
    }
}
