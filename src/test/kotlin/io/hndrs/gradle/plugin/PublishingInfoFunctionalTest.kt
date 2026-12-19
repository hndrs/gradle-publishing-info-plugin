package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.GradleRunner
import org.w3c.dom.Document
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.xpath.XPathFactory
import kotlin.io.path.createTempDirectory

internal class PublishingInfoFunctionalTest : StringSpec({
    "a standalone project applies its metadata to every Maven publication" {
        withProject {
            resolve("settings.gradle.kts").writeText("rootProject.name = \"standalone\"")
            resolve("build.gradle.kts").writeText(
                """
                plugins {
                    id("io.hndrs.publishing-info")
                    `maven-publish`
                }
                publishing {
                    publications {
                        create<MavenPublication>("first")
                        create<MavenPublication>("second")
                    }
                }
                publishingInfo {
                    name = "Tools & Utilities"
                    description = "A standalone project"
                }
                """.trimIndent()
            )

            runner("generatePomFileForFirstPublication", "generatePomFileForSecondPublication", isolated = false).build()

            for (publication in listOf("first", "second")) {
                assertSoftly(pom(publication)) {
                    value("name") shouldBe "Tools & Utilities"
                    value("description") shouldBe "A standalone project"
                    value("count(licenses/license)") shouldBe "0"
                }
            }
        }
    }

    "the isolated sample inherits settings metadata and overrides names even after configuration cache reuse" {
        withProject {
            copySample()
            val build = runner(
                "build",
                "generatePomFileForSamplePublication",
                "generatePomFileForSubproject1Publication",
                "generatePomFileForSubproject2Publication"
            )
            build.build()
            // Force fresh XML generation from the cached configuration.
            for (module in listOf(this, resolve("subproject1"), resolve("subproject2"))) {
                module.resolve("build/publications").deleteRecursively()
            }
            build.build().output shouldContain "Configuration cache entry reused."

            pom("sample").checkSampleMetadata("Root Project")
            resolve("subproject1").pom("subproject1").checkSampleMetadata("SubProject1")
            resolve("subproject2").pom("subproject2").checkSampleMetadata("SubProject2")
        }
    }

    "shared defaults work without a root publication and respect local and publication overrides" {
        withProject {
            copySample()
            resolve("build.gradle.kts").writeText("")
            resolve("subproject2/build.gradle.kts").writeText("plugins { `maven-publish` }")
            resolve("subproject1/build.gradle.kts").writeText(
                """
                import io.hndrs.gradle.plugin.License

                plugins { `maven-publish` }
                publishingInfo {
                    applyFromRoot = true
                    name = "Local"
                    description = providers.provider { "Local description" }
                    license = License("https://example.org/license", "Local license")
                }
                publishing.publications.register<MavenPublication>("library") {
                    pom.name.set("Publication")
                }
                """.trimIndent()
            )

            runner("help", ":subproject1:generatePomFileForLibraryPublication").build()
            assertSoftly(resolve("subproject1").pom("library")) {
                value("name") shouldBe "Publication"
                value("description") shouldBe "Local description"
                value("inceptionYear") shouldBe "2021"
                value("count(licenses/license)") shouldBe "1"
                value("licenses/license/name") shouldBe "Local license"
            }
        }
    }

    "a subproject without applyFromRoot keeps only its own metadata" {
        withProject {
            copySample()
            resolve("subproject1/build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing.publications.create<MavenPublication>("subproject1")
                publishingInfo { name = "Independent" }
                """.trimIndent()
            )
            runner(":subproject1:generatePomFileForSubproject1Publication").build()

            assertSoftly(resolve("subproject1").pom("subproject1")) {
                value("name") shouldBe "Independent"
                value("count(description | licenses | developers | contributors | organization | scm)") shouldBe "0"
            }
        }
    }
})

private fun withProject(test: File.() -> Unit) {
    val directory = createTempDirectory("publishing-info-").toFile()
    try {
        directory.test()
    } finally {
        directory.deleteRecursively()
    }
}

private fun File.copySample() {
    val sample = requireNotNull(PublishingInfoFunctionalTest::class.java.getResource("/sample"))
    File(sample.toURI()).copyRecursively(this)
    // TestKit injects the plugin instead of resolving the sample's included build.
    val settings = resolve("settings.gradle.kts")
    settings.writeText(settings.readText().replace("""includeBuild("../")""", ""))
}

private fun File.runner(vararg tasks: String, isolated: Boolean = true): GradleRunner = GradleRunner.create()
    .withProjectDir(this)
    .withPluginClasspath()
    .apply { System.getProperty("testGradleVersion")?.let { withGradleVersion(it) } }
    .withArguments(*tasks, "-Dorg.gradle.unsafe.isolated-projects=$isolated", "--configuration-cache", "--stacktrace")

private fun File.pom(publication: String): Document =
    DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(resolve("build/publications/$publication/pom-default.xml"))

private fun Document.value(expression: String): String =
    XPathFactory.newInstance().newXPath().evaluate(expression, documentElement)

private fun Document.checkSampleMetadata(expectedName: String) {
    val repository = "https://github.com/hndrs/gradle-publishing-info-plugin"
    assertSoftly(this) {
        value("name") shouldBe expectedName
        value("description") shouldBe "Sample Project to test Publishing Info Plugin"
        value("url") shouldBe repository
        value("inceptionYear") shouldBe "2021"
        value("organization/name") shouldBe "Your Org"
        value("organization/url") shouldBe "https://yourdomain.com"
        value("scm/url") shouldBe repository
        value("scm/connection") shouldBe "scm:git:git://github.com/hndrs/gradle-publishing-info-plugin"
        value("count(licenses/license)") shouldBe "1"
        value("licenses/license/name") shouldBe "MIT License"
        value("licenses/license/url") shouldBe "$repository/blob/main/LICENSE"
        value("count(developers/developer)") shouldBe "1"
        value("developers/developer/id") shouldBe "marvinschramm"
        value("developers/developer/name") shouldBe "Maintainers Name"
        value("developers/developer/email") shouldBe "maintainer@email.com"
        value("count(contributors/contributor)") shouldBe "1"
        value("contributors/contributor/name") shouldBe "Contributer Name"
        value("contributors/contributor/email") shouldBe "contributers email"
    }
}
