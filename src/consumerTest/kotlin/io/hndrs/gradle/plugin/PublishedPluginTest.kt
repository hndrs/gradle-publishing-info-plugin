package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.GradleRunner
import org.w3c.dom.Document
import java.io.File
import java.util.jar.JarFile
import kotlin.io.path.createTempDirectory

internal class PublishedPluginTest : StringSpec({
    "publishes all Kotlin DSL modules with the packaged JSON and YAML parsers" {
        withConsumer("kotlin") { runner ->
            runner.build()
            runner.build().output shouldContain "Configuration cache entry reused."
            val modules = listOf("sample", "subproject1", "subproject2")
            publishedArtifacts() shouldBe modules.sorted()
            for (module in modules) {
                val overridden = module == "subproject1"
                assertSoftly(publication(module)) {
                    value("name") shouldBe module
                    value("organization/name") shouldBe if (overridden) "Module team" else "Example"
                    value("organization/url") shouldBe "https://example.org"
                    value("scm/tag") shouldBe if (overridden) "module-tag" else "shared-tag"
                    value("scm/url") shouldBe "https://github.com/example/library"
                    value("issueManagement/system") shouldBe if (overridden) "Module tracker" else "Shared tracker"
                    value("issueManagement/url") shouldBe "https://example.org/issues"
                    value("ciManagement/system") shouldBe "Shared CI"
                    value("ciManagement/url") shouldBe if (overridden) {
                        "https://example.org/module/ci"
                    } else {
                        "https://example.org/ci"
                    }
                    value("count(licenses/license)") shouldBe "1"
                    value("licenses/license/name") shouldBe "MIT"
                }
            }
        }
    }

    "publishes distinct plugin markers that resolve the implementation offline" {
        withConsumer("plugin") { runner ->
            runner.build()
            val implementation = resolve("org/example/example-plugins/1.0.0/example-plugins-1.0.0.pom").readPom()
            assertSoftly(implementation) {
                value("name") shouldBe "Example plugins"
                value("description") shouldBe "Shared implementation"
                checkPluginMetadata()
            }

            for (plugin in listOf("first", "second")) {
                val id = "org.example.$plugin"
                val artifact = "$id.gradle.plugin"
                val marker = resolve("org/example/$plugin/$artifact/1.0.0/$artifact-1.0.0.pom").readPom()
                val title = plugin.replaceFirstChar { it.uppercase() }
                assertSoftly(marker) {
                    value("groupId") shouldBe id
                    value("artifactId") shouldBe artifact
                    value("version") shouldBe "1.0.0"
                    value("packaging") shouldBe "pom"
                    value("name") shouldBe "$title plugin"
                    value("description") shouldBe "$title marker"
                    value("count(dependencies/dependency)") shouldBe "1"
                    value("dependencies/dependency/groupId") shouldBe "org.example"
                    value("dependencies/dependency/artifactId") shouldBe "example-plugins"
                    value("dependencies/dependency/version") shouldBe "1.0.0"
                    checkPluginMetadata()
                }
            }

            runner.withProjectDir(resolveSibling("consumer"))
                .withArguments("fromFirstPlugin", "fromSecondPlugin", "--offline", "--stacktrace")
                .build()
        }
    }

    "publishes Groovy DSL metadata with publication overrides" {
        withConsumer("groovy") { runner ->
            runner.build()
            publishedArtifacts() shouldBe listOf("groovy-library")
            assertSoftly(publication("groovy-library")) {
                value("name") shouldBe "Publication name"
                value("url") shouldBe "https://bitbucket.org/example/library"
                value("count(licenses/license)") shouldBe "1"
                value("licenses/license/distribution") shouldBe "repo"
                value("licenses/license/name") shouldBe "Apache License 2.0"
                value("licenses/license/url") shouldBe "https://spdx.org/licenses/Apache-2.0.html"
                value("count(developers/developer)") shouldBe "1"
                value("developers/developer/roles/role") shouldBe "maintainer"
                value("developers/developer/name") shouldBe "Alex"
                value("developers/developer/email") shouldBe "alex@example.org"
                value("count(developers/developer/id)") shouldBe "0"
                value("count(contributors/contributor)") shouldBe "1"
                value("contributors/contributor/name") shouldBe "Pat"
                value("contributors/contributor/email") shouldBe "pat@example.org"
                value("organization/name") shouldBe "Publication team"
                value("scm/url") shouldBe "https://example.org/source"
                value("scm/connection") shouldBe "scm:git:https://bitbucket.org/example/library.git"
                value("organization/url") shouldBe "https://example.org"
            }
        }
    }
})

private fun Document.checkPluginMetadata() {
    value("url") shouldBe "https://github.com/example/plugins"
    value("organization/name") shouldBe "Example team"
    value("count(licenses/license)") shouldBe "1"
    value("licenses/license/name") shouldBe "MIT License"
    value("count(developers/developer)") shouldBe "1"
    value("developers/developer/name") shouldBe "Alex"
}

private fun withConsumer(fixture: String, verify: File.(GradleRunner) -> Unit) {
    val directory = createTempDirectory("published-plugin-").toFile()
    try {
        val source = requireNotNull(PublishedPluginTest::class.java.getResource("/$fixture"))
        File(source.toURI()).copyRecursively(directory)
        val repository = directory.resolve("repository")
        // Resolve via the plugin marker. Injecting the plugin classpath would bypass the publication.
        val runner = GradleRunner.create()
            .apply { System.getProperty("testGradleVersion")?.let { withGradleVersion(it) } }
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
    return File("$base.pom").readPom().also {
        assertSoftly(it) {
            value("groupId") shouldBe "io.hndrs.gradle.sample"
            value("artifactId") shouldBe module
            value("version") shouldBe "1.0.0"
        }
    }
}
