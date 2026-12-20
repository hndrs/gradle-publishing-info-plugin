package io.hndrs.gradle.plugin

import org.gradle.testkit.runner.GradleRunner
import java.io.File
import kotlin.io.path.createTempDirectory

internal fun withProject(test: File.() -> Unit) {
    val directory = createTempDirectory("publishing-info-").toFile()
    try {
        directory.test()
    } finally {
        directory.deleteRecursively()
    }
}

internal fun File.runner(
    vararg tasks: String,
    buildCache: Boolean = false,
    configurationCache: Boolean = true,
    isolated: Boolean = configurationCache
): GradleRunner = GradleRunner.create()
    .withProjectDir(this)
    .withPluginClasspath()
    .apply { System.getProperty("testGradleVersion")?.let { withGradleVersion(it) } }
    .withArguments(
        *tasks,
        "-Dorg.gradle.unsafe.isolated-projects=$isolated",
        if (buildCache) "--build-cache" else "--no-build-cache",
        if (configurationCache) "--configuration-cache" else "--no-configuration-cache",
        "--configuration-cache-problems=fail",
        "--stacktrace"
    )

internal fun File.importProject(shared: String, local: String = "") {
    resolve("settings.gradle.kts").writeText(
        """
        plugins {
            id("jacoco-testkit-coverage")
            id("io.hndrs.publishing-info")
        }
        rootProject.name = "library"
        publishingInfo {
            $shared
        }
        """.trimIndent()
    )
    resolve("build.gradle.kts").writeText(
        """
        plugins { `maven-publish` }
        publishingInfo {
            $local
        }
        publishing.publications.create<MavenPublication>("library")
        """.trimIndent()
    )
}

internal fun File.copySample() {
    val sample = requireNotNull(PublishingInfoFunctionalTest::class.java.getResource("/sample"))
    File(sample.toURI()).copyRecursively(this)
    // TestKit injects the plugin instead of resolving the sample's included build.
    val settings = resolve("settings.gradle.kts")
    settings.writeText(
        settings.readText()
            .replace("""includeBuild("../")""", "")
            .replace("plugins {", "plugins {\n    id(\"jacoco-testkit-coverage\")")
    )
}

internal fun File.pomRunner(vararg options: String): GradleRunner =
    runner("generatePomFileForLibraryPublication", *options, buildCache = true)
