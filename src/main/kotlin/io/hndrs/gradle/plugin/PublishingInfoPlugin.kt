package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.imports.loadImports
import io.hndrs.gradle.plugin.validation.MetadataProblemCollector
import io.hndrs.gradle.plugin.validation.validate
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.logging.Logging
import org.gradle.api.model.ObjectFactory
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import javax.inject.Inject

private val log = Logging.getLogger(PublishingInfoPlugin::class.java)

/**
 * Registers `publishingInfo` in settings and in each project that applies `maven-publish`.
 *
 * Validates settings once and project overrides after each project is evaluated.
 * Explicit POM values remain under the control of the publication.
 */
class PublishingInfoPlugin @Inject constructor(private val settingsObjects: ObjectFactory) : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val shared = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            log.info("[publishing-info] Configuring shared Maven publishing metadata")
            val findings = settingsObjects.newInstance(MetadataProblemCollector::class.java, "settings")
            shared.loadImports(settings.providers, settings.gradle, settingsObjects, findings)
            shared.validate(findings)
            if (log.isDebugEnabled) {
                log.debug("[publishing-info] {}", shared.metadataSummary())
            }
        }
        settings.gradle.lifecycle.beforeProject {
            configurePublishingInfo(shared)
        }
        settings.gradle.lifecycle.afterProject {
            val overrides = extensions.findByType(PublishingInfoExtension::class.java) ?: return@afterProject
            val scope = if (path == ":") "root project '$name'" else path
            val findings = objects.newInstance(MetadataProblemCollector::class.java, scope)
            overrides.loadImports(providers, gradle, objects, findings)
            overrides.validate(findings)
            configurePomSections(shared, overrides)
        }
    }
}

private val Project.mavenPublications
    get() = extensions.getByType(PublishingExtension::class.java).publications
        .withType(MavenPublication::class.java)

/**
 * Registers project overrides when `maven-publish` is applied. Provider-backed POM
 * conventions let the build script supply values later. Project metadata takes
 * precedence over [shared], with the project name and description as final fallbacks.
 * Custom properties merge by key.
 */
internal fun Project.configurePublishingInfo(shared: PublishingInfoExtension) {
    val projectName = name
    val projectDescription = providers.provider { description }
    pluginManager.withPlugin("maven-publish") {
        val overrides = extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        mavenPublications.configureEach {
            pom.name.convention(overrides.name.orElse(shared.name).orElse(projectName))
            pom.description.convention(overrides.description.orElse(shared.description).orElse(projectDescription))
            pom.url.convention(overrides.url.orElse(shared.url))
            pom.inceptionYear.convention(overrides.inceptionYear.orElse(shared.inceptionYear))
            pom.properties.putAll(shared.properties)
            pom.properties.putAll(overrides.properties)
        }
    }
}

/**
 * Applies nested sections once the project has declared its overrides and imports.
 * Maven adds list entries eagerly, so we must choose the project or shared list before
 * adding it to each POM. Entries already declared on the publication remain in place.
 */
internal fun Project.configurePomSections(shared: PublishingInfoExtension, overrides: PublishingInfoExtension) {
    overrides.inheritSections(shared)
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
