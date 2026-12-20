package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.GradleRunner
import org.w3c.dom.Document
import java.io.File
import java.util.jar.JarFile
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.xpath.XPathFactory
import kotlin.io.path.createTempDirectory

internal class PublishedPluginTest : StringSpec({
    for (version in System.getProperty("consumerVersions").split(',')) {
        "Gradle $version publishes all Kotlin DSL modules with the packaged JSON and YAML parsers" {
            withConsumer("kotlin", version) { runner ->
                runner.build()
                runner.build().output shouldContain "Configuration cache entry reused."
                val modules = listOf("sample", "subproject1", "subproject2")
                publishedArtifacts() shouldBe modules.sorted()
                for (module in modules) {
                    assertSoftly(publication(module)) {
                        value("name") shouldBe module
                        value("organization/name") shouldBe if (module == "subproject1") "Module team" else "Example"
                        value("organization/url") shouldBe "https://example.org"
                        value("count(licenses/license)") shouldBe "1"
                        value("licenses/license/name") shouldBe "MIT"
                    }
                }
            }
        }

        "Gradle $version publishes Groovy DSL metadata with publication overrides" {
            withConsumer("groovy", version) { runner ->
                runner.build()
                publishedArtifacts() shouldBe listOf("groovy-library")
                assertSoftly(publication("groovy-library")) {
                    value("name") shouldBe "Publication name"
                    value("organization/name") shouldBe "Example"
                }
            }
        }
    }
})

private fun withConsumer(fixture: String, version: String, verify: File.(GradleRunner) -> Unit) {
    val directory = createTempDirectory("published-plugin-").toFile()
    try {
        val source = requireNotNull(PublishedPluginTest::class.java.getResource("/$fixture"))
        File(source.toURI()).copyRecursively(directory)
        val repository = directory.resolve("repository")
        // Resolve via the plugin marker. Injecting the plugin classpath would bypass the publication.
        val runner = GradleRunner.create()
            .withGradleVersion(version)
            .withProjectDir(directory)
            .withArguments(
                "publishToMavenLocal", "-Dmaven.repo.local=$repository",
                "-PpluginRepository=${System.getProperty("pluginRepository")}",
                "-PpluginVersion=${System.getProperty("pluginVersion")}",
                "--configuration-cache", "--configuration-cache-problems=fail", "--stacktrace"
            )
        repository.verify(runner)
    } finally {
        directory.deleteRecursively()
    }
}

private fun File.publishedArtifacts() = walkTopDown().filter { it.extension == "pom" }
    .map { it.parentFile.parentFile.name }.sorted().toList()

private fun File.publication(module: String): Document {
    val base = resolve("io/hndrs/gradle/sample/$module/1.0.0/$module-1.0.0")
    JarFile("$base.jar").use { jar ->
        jar.getJarEntry("io/hndrs/gradle/sample/SampleClass.class")?.isDirectory shouldBe false
    }
    return DocumentBuilderFactory.newDefaultInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(File("$base.pom")).also {
        assertSoftly(it) {
            value("groupId") shouldBe "io.hndrs.gradle.sample"
            value("artifactId") shouldBe module
            value("version") shouldBe "1.0.0"
        }
    }
}

private fun Document.value(expression: String): String =
    XPathFactory.newInstance().newXPath().evaluate(expression, documentElement)
