package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainOnlyOnce
import io.kotest.matchers.string.shouldNotContain

internal class PublishingInfoTaskFunctionalTest : StringSpec({
    "inspection prints final POM fields for each publication without publishing" {
        withProject {
            importProject(
                shared = """
                    github("example/library")
                    organization("Example", "https://example.org")
                    license("MIT")
                    developer("Alex", "alex@example.org", id = "alex")
                """,
                local = """
                    fromJson(file("metadata.json"))
                    organization("Core")
                """
            )
            resolve("metadata.json").writeText("""{"description":"Imported description"}""")
            resolve("build.gradle.kts").appendText(
                """

                group = "org.example"
                version = "1.0"
                publishing.publications.named<MavenPublication>("library") {
                    pom {
                        name = "Custom name"
                        properties.put("team.name", "Core team")
                        withXml { asNode().appendNode("inceptionYear", "2020") }
                    }
                }
                publishing.publications.register<MavenPublication>("other") {
                    pom.name = "Other name"
                }
                tasks.named<org.gradle.api.publish.maven.tasks.GenerateMavenPom>("generatePomFileForLibraryPublication") {
                    destination = file("build/custom.xml")
                }
                """.trimIndent()
            )
            val report = runner("publishingInfo")
            val result = report.build()
            result.tasks.map { it.path }.toSet() shouldBe setOf(
                ":generatePomFileForLibraryPublication", ":generatePomFileForOtherPublication", ":publishingInfo"
            )
            assertSoftly(result.output) {
                this shouldContain "Publication: library"
                this shouldContain "Coordinates: org.example:library:1.0"
                this shouldContainOnlyOnce "Name: Custom name"
                this shouldContain "Publication: other"
                this shouldContainOnlyOnce "Name: Other name"
                this shouldContain "Description: Imported description"
                this shouldContainOnlyOnce "Inception year: 2020"
                this shouldContain "Name: Core"
                this shouldContain "URL: https://example.org"
                this shouldContain "MIT License"
                this shouldContain "Email: alex@example.org"
                this shouldContain "Connection: scm:git:https://github.com/example/library.git"
                this shouldContainOnlyOnce "team.name: Core team"
                this shouldContain "Metadata validation: No problems found."
            }
            assertSoftly(report.build().output) {
                this shouldContain "Reusing configuration cache"
                this shouldContainOnlyOnce "Name: Custom name"
            }
        }
    }

    "a project without publications has an empty report" {
        withProject {
            importProject("")
            resolve("build.gradle.kts").writeText("plugins { `maven-publish` }")
            runner("publishingInfo").build().output shouldContain "No Maven publications configured."
        }
    }

    "a scoped report shows shared warnings only for the requested project" {
        withProject {
            copySample()
            resolve("settings.gradle.kts").appendText("\npublishingInfo { inceptionYear = \"bad\" }")
            assertSoftly(runner(":subproject1:publishingInfo").build().output) {
                this shouldContain "Publishing metadata for :subproject1"
                this shouldContain "Metadata validation: Warnings reported"
                this shouldNotContain "Publication: subproject2"
            }
        }
    }
})
