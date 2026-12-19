package io.hndrs.gradle.plugin

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.api.plugins.PluginAware
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

class PublishingInfoPlugin : Plugin<PluginAware> {
    override fun apply(target: PluginAware) {
        when (target) {
            is Settings -> {
                val defaults = target.extensions.create("publishingInfo", PublishingInfoExtension::class.java)
                // Gradle isolates the action and its captured defaults for each project.
                target.gradle.lifecycle.beforeProject {
                    pluginManager.apply(PublishingInfoPlugin::class.java)
                    extensions.getByType(PublishingInfoExtension::class.java).sharedDefaults = defaults
                }
            }
            is Project -> target.configurePublishingInfo()
            else -> error("Apply publishing-info to settings or a project")
        }
    }
}

private fun Project.configurePublishingInfo() {
    val info = extensions.create("publishingInfo", PublishingInfoExtension::class.java)
    // Nested Maven POM blocks require concrete entries once the local DSL has been configured.
    afterEvaluate {
        pluginManager.withPlugin("maven-publish") {
            val shared = info.sharedDefaults?.takeIf { path == ":" || info.applyFromRoot.get() }
            extensions.getByType(PublishingExtension::class.java).publications
                .withType(MavenPublication::class.java).configureEach {
                    pom.configureMetadata(info, shared)
                }
        }
    }
}
