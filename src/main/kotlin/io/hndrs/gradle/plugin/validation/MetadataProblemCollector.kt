package io.hndrs.gradle.plugin.validation

import org.gradle.api.GradleException
import org.gradle.api.problems.Problem
import org.gradle.api.problems.ProblemGroup
import org.gradle.api.problems.ProblemId
import org.gradle.api.problems.Problems
import org.gradle.api.problems.Severity
import org.gradle.util.GradleVersion
import javax.inject.Inject

internal abstract class MetadataProblemCollector @Inject constructor(
    private val scope: String,
    private val problems: Problems
) {
    private val reporter = problems.reporter
    private val supportsProblemGroups = GradleVersion.current().baseVersion >= GradleVersion.version("9.9.0")
    private val errors = mutableMapOf<String, Problem>()
    private val warnings = mutableListOf<Problem>()

    /**
     * Reports warnings only when validation found no errors.
     *
     * @return true when warnings were reported.
     * @throws GradleException if validation failed, with one message per distinct error label.
     */
    fun report(): Boolean {
        if (errors.isNotEmpty()) {
            val failure = GradleException(errors.keys.joinToString("\n"))
            throw reporter.throwing(failure, errors.values)
        }
        if (warnings.isEmpty()) return false
        reporter.report(warnings)
        return true
    }

    fun add(field: String, title: String, solution: String, severity: Severity = Severity.WARNING) {
        val label = "$title ($scope: $field)"
        val problem = createProblem(title, label, solution, severity)
        if (severity == Severity.ERROR) errors[label] = problem else warnings += problem
    }

    @Suppress("DEPRECATION") // Gradle 9.0–9.8 require the original Problems API.
    private fun createProblem(title: String, label: String, solution: String, severity: Severity): Problem {
        val id = if (supportsProblemGroups) {
            problems.groups.delivery.publishing.group("Publishing metadata").problemId(title)
        } else {
            val group = ProblemGroup.create("publishing-info", "Publishing metadata")
            ProblemId.create(title.lowercase().replace(' ', '-'), title, group)
        }
        return reporter.create(id) {
            if (!supportsProblemGroups) severity(severity)
            contextualLabel(label)
            solution(solution)
        }
    }
}
