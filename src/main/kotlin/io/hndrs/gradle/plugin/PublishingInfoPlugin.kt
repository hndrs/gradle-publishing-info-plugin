package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.validation.validate
import javax.inject.Inject
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.logging.Logging
import org.gradle.api.problems.Problems
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

private val log = Logging.getLogger(PublishingInfoPlugin::class.java)

/**
 * Registers the `publishingInfo` block in settings and applies its [PublishingInfoExtension]
 * to every Maven publication in projects that apply `maven-publish`.
 *
 * Shared metadata is validated once when settings evaluation finishes, even for tasks
 * that do not publish artifacts. Publication-specific overrides are outside that check.
 */
class PublishingInfoPlugin @Inject constructor(private val problems: Problems) : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val extension = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            log.info("[publishing-info] Configuring shared Maven publishing metadata")
            extension.validate(problems)
            if (log.isDebugEnabled) {
                log.debug("[publishing-info] {}", extension.metadataSummary())
            }
        }
        settings.gradle.lifecycle.beforeProject {
            configurePublishingInfo(extension)
        }
    }
}

internal fun Project.configurePublishingInfo(defaults: PublishingInfoExtension) {
    val projectName = name
    val projectPath = path
    val projectDescription = providers.provider { description }
    pluginManager.withPlugin("maven-publish") {
        extensions.getByType(PublishingExtension::class.java).publications
            .withType(MavenPublication::class.java).configureEach {
                pom.name.convention(defaults.name.orElse(projectName))
                pom.description.convention(defaults.description.orElse(projectDescription))
                pom.url.convention(defaults.url)
                pom.inceptionYear.convention(defaults.inceptionYear)
                pom.properties.putAll(defaults.properties)

                pom.configureIssueManagement(defaults)
                pom.configureCiManagement(defaults)
                pom.configureMailingLists(defaults)
                pom.configureOrganization(defaults)
                pom.configureScm(defaults)
                pom.configureLicenses(defaults)
                pom.configureDevelopers(defaults)
                pom.configureContributors(defaults)
                log.info("[publishing-info] Configured publication '{}' in project '{}'", name, projectPath)
            }
    }
}
