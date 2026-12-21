package io.hndrs.gradle.plugin

import io.hndrs.gradle.plugin.imports.loadImports
import io.hndrs.gradle.plugin.imports.prepareImports
import io.hndrs.gradle.plugin.validation.MetadataProblemCollector
import io.hndrs.gradle.plugin.validation.validate
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.logging.Logging
import org.gradle.api.model.ObjectFactory
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import javax.inject.Inject

private val log = Logging.getLogger(PublishingInfoPlugin::class.java)

/**
 * Registers `publishingInfo` in settings and in each project that applies `maven-publish`.
 *
 * Resolves scopes containing remote imports only for projects with POM generation in the task graph.
 * Explicit POM values remain under the control of the publication.
 */
class PublishingInfoPlugin @Inject constructor(private val settingsObjects: ObjectFactory) : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val shared = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            log.info("[publishing-info] Configuring shared Maven publishing metadata")
            val findings = settingsObjects.newInstance(MetadataProblemCollector::class.java, "settings")
            shared.restoreMissingCollections()
            shared.prepareImports(settings.providers, settings.gradle, settingsObjects, findings)
            shared.finalizeEntryCollections()
            shared.validate(findings)
            if (shared.imports.isNotEmpty()) {
                // Isolation snapshots an implicit empty list as an explicit override. Preserve absence.
                shared.metadataLists.filter { it.get().isEmpty() }.forEach { it.unsetConvention() }
            } else if (log.isDebugEnabled) {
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
            overrides.restoreMissingCollections()
            overrides.prepareImports(providers, gradle, objects, findings)
            overrides.validate(findings)
            if (shared.imports.isEmpty() && overrides.imports.isEmpty()) {
                configurePomSections(shared, overrides)
            } else {
                configureWhenGeneratingPom(shared, overrides, scope)
            }
        }
    }
}

private val PublishingInfoExtension.metadataLists
    get() = listOf(licenses, developers, contributors, mailingLists)

// A missing provider masks Gradle's empty convention. Restore it before imports and
// validation, leaving explicitly empty lists present so they still clear inherited entries.
private fun PublishingInfoExtension.restoreMissingCollections() {
    metadataLists.filterNot { it.isPresent }.forEach { it.unset().convention(emptyList()) }
    if (!properties.isPresent) properties.unset().convention(emptyMap())
}

// Older Gradle versions cannot isolate settings providers inside Maven list entries.
// Capture their values before the project lifecycle callbacks cross that boundary.
private fun PublishingInfoExtension.finalizeEntryCollections() {
    developers.get().forEach {
        it.roles.finalizeValue()
        it.properties.finalizeValue()
    }
    contributors.get().forEach {
        it.roles.finalizeValue()
        it.properties.finalizeValue()
    }
    mailingLists.get().forEach { it.otherArchives.finalizeValue() }
}

/**
 * Task realization alone is insufficient: listing tasks realizes generators too, and plugin
 * marker publications can be registered late. Check the scheduled tasks before resolving imports.
 */
private fun Project.configureWhenGeneratingPom(
    shared: PublishingInfoExtension,
    overrides: PublishingInfoExtension,
    scope: String
) {
    val generators = tasks.withType(GenerateMavenPom::class.java)
    gradle.taskGraph.whenReady {
        if (generators.names.none { hasTask(absoluteProjectPath(it)) }) return@whenReady
        if (shared.imports.isNotEmpty()) {
            shared.restoreMissingCollections()
            resolveImports(shared, "settings")
            if (log.isDebugEnabled) log.debug("[publishing-info] {}", shared.metadataSummary())
        }
        if (overrides.imports.isNotEmpty()) resolveImports(overrides, scope)
        configurePomSections(shared, overrides)
    }
}

private fun Project.resolveImports(metadata: PublishingInfoExtension, scope: String) {
    val findings = objects.newInstance(MetadataProblemCollector::class.java, scope)
    metadata.loadImports(providers, gradle, objects, findings)
    metadata.validate(findings)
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
        registerPublishingInfoTask(mavenPublications, shared, overrides)
        mavenPublications.configureEach {
            pom.name.inherit(overrides.name.orElse(shared.name).orElse(projectName))
            pom.description.inherit(overrides.description.orElse(shared.description).orElse(projectDescription))
            pom.url.inherit(overrides.url.orElse(shared.url))
            pom.inceptionYear.inherit(overrides.inceptionYear.orElse(shared.inceptionYear))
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
