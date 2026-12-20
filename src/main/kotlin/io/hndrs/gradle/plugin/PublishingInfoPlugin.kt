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

private val legacyProblemsApi = GradleVersion.current().baseVersion < GradleVersion.version("9.9.0")

@Suppress("DEPRECATION") // Gradle 9.0–9.8 require the original Problems API.
private fun Problems.idFor(issue: MetadataIssue): ProblemId =
    if (legacyProblemsApi) {
        ProblemId.create(issue.key, issue.title, ProblemGroup.create("publishing-info", "Publishing metadata"))
    } else {
        groups.delivery.publishing.group("publishing-info").problemId(issue.key)
    }

internal fun reportMetadataProblems(issues: List<MetadataProblem>, problems: Problems) {
    if (issues.isEmpty()) return

    val reporter = problems.reporter
    val (errors, warnings) = issues.partition { it.isError }

    fun MetadataProblem.toProblem() = reporter.create(problems.idFor(issue)) {
        // Gradle before 9.9 defaults to WARNING even for problems passed to throwing().
        @Suppress("DEPRECATION")
        if (legacyProblemsApi && isError) severity(Severity.ERROR)
        contextualLabel(message)
        solution(issue.solution)
    }

    warnings.forEach { reporter.report(it.toProblem()) }
    if (errors.isNotEmpty()) {
        val failure = GradleException(errors.joinToString("\n") { it.message })
        throw reporter.throwing(failure, errors.map { it.toProblem() })
    }
}
