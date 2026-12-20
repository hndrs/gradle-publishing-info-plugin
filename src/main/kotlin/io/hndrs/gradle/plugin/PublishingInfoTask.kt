package io.hndrs.gradle.plugin

import org.gradle.api.DefaultTask
import org.gradle.api.NamedDomainObjectSet
import org.gradle.api.Project
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Discover publications when Gradle resolves task dependencies, including late plugin markers. */
internal fun Project.registerPublishingInfoTask(
    publications: NamedDomainObjectSet<MavenPublication>,
    shared: PublishingInfoExtension,
    overrides: PublishingInfoExtension
) {
    val projectPath = path
    val warnings = providers.provider { shared.hasValidationWarnings || overrides.hasValidationWarnings }
    val generators = providers.provider {
        publications.names.associateWith { publication ->
            val taskName = "generatePomFileFor${publication.replaceFirstChar { it.uppercase() }}Publication"
            tasks.named(taskName, GenerateMavenPom::class.java).get()
        }
    }
    tasks.register("publishingInfo", PublishingInfoTask::class.java) {
        group = "publishing"
        description = "Displays effective Maven publishing metadata."
        module.set(projectPath)
        hasWarnings.set(warnings)
        dependsOn(generators.map { it.values })
        poms.set(generators.map { byName -> byName.mapValues { it.value.destination } })
        inputs.files(poms.map { it.values })
    }
}

@DisableCachingByDefault(because = "Displays a report in the console")
internal abstract class PublishingInfoTask : DefaultTask() {
    @get:Input abstract val module: Property<String>
    @get:Input abstract val hasWarnings: Property<Boolean>
    // The files are declared as task inputs separately to retain publication names for display.
    @get:Internal abstract val poms: MapProperty<String, File>

    @TaskAction
    fun inspect() {
        val files = poms.get()
        logger.quiet("Publishing metadata for ${module.get()}")
        if (files.isEmpty()) {
            logger.quiet("No Maven publications configured.")
            return
        }
        val builder = DocumentBuilderFactory.newDefaultInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        for ((name, file) in files) {
            val pom = builder.parse(file).documentElement
            logger.quiet("\nPublication: $name\n${pom.summary()}")
        }
        val status = if (hasWarnings.get()) "Warnings reported. See the Gradle Problems report." else "No problems found."
        logger.quiet("\nMetadata validation: $status")
    }
}

// Read only direct children so dependency metadata cannot be mistaken for project metadata.
private fun Element.children() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
private fun Element.child(name: String) = children().firstOrNull { it.tagName == name }
private fun Element.field(name: String) = child(name)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

private val controlCharacters = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]")
private val wordBoundary = Regex("(?<=[a-z])(?=[A-Z])")

private fun Element.summary() = buildString {
    val coordinates = listOf("groupId", "artifactId", "version").joinToString(":") { field(it) ?: "?" }
    appendLine("  Coordinates: ${coordinates.replace(controlCharacters, " ")}")
    for (name in listOf(
        "name", "description", "inceptionYear", "url", "organization", "licenses", "developers",
        "contributors", "mailingLists", "scm", "issueManagement", "ciManagement", "properties"
    )) {
        child(name)?.let { appendField(it, "  ") }
    }
}.trimEnd()

private fun StringBuilder.appendField(element: Element, indent: String, property: Boolean = false) {
    val label = when {
        property -> element.tagName
        element.tagName == "id" -> "ID"
        element.tagName == "scm" -> "SCM"
        element.tagName == "url" -> "URL"
        element.tagName == "ciManagement" -> "CI management"
        else -> element.tagName.replace(wordBoundary, " ").lowercase().replaceFirstChar { it.uppercase() }
    }
    append("$indent$label:")
    val children = element.children()
    if (children.isEmpty()) {
        appendLine(" ${element.textContent.trim().replace(controlCharacters, " ")}")
        return
    }
    appendLine()
    for (child in children) {
        appendField(child, "$indent  ", element.tagName == "properties")
    }
}
