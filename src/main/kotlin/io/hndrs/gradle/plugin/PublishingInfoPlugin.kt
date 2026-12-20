package io.hndrs.gradle.plugin

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.problems.ProblemGroup
import org.gradle.api.problems.ProblemId
import org.gradle.api.problems.Problems
import org.gradle.api.problems.Severity
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.util.GradleVersion
import javax.inject.Inject

class PublishingInfoPlugin @Inject constructor(private val problems: Problems) : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val defaults = settings.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
        settings.gradle.settingsEvaluated {
            problems.reportMetadata(defaults.validate())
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

@Suppress("DEPRECATION") // Gradle 9.0–9.8 require the original Problems API.
internal fun Problems.reportMetadata(findings: List<MetadataProblem>) {
    if (findings.isEmpty()) return

    val errors = findings.filter { it.isError }
    val legacy = GradleVersion.current().baseVersion < GradleVersion.version("9.9.0")
    val reports = errors.ifEmpty { findings }.map { finding ->
        val key = finding.title.lowercase().replace(' ', '-')
        val id = if (legacy) {
            ProblemId.create(key, finding.title, ProblemGroup.create("publishing-info", "Publishing metadata"))
        } else {
            groups.delivery.publishing.group("publishing-info").problemId(key)
        }
        reporter.create(id) {
            if (legacy && finding.isError) severity(Severity.ERROR)
            contextualLabel(finding.message)
            solution(finding.solution)
        }
    }

    if (errors.isNotEmpty()) {
        val failure = GradleException(errors.joinToString("\n") { it.message })
        throw reporter.throwing(failure, reports)
    }
    reporter.report(reports)
}
