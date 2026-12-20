package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainOnlyOnce
import io.kotest.matchers.string.shouldNotContain
import org.gradle.util.GradleVersion

internal class DiagnosticsFunctionalTest : StringSpec({
    "shared warnings appear once each across all sample publications and generation succeeds" {
        withProject {
            copySample()
            resolve("settings.gradle.kts").appendText(
                """

                publishingInfo {
                    inceptionYear = "yesterday"
                    url = "https:/missing-host"
                    mailingList {
                        archive = "relative-archive"
                        otherArchives.add("relative-other")
                    }
                    contributor { organizationUrl = "relative-organization" }
                    license {}
                    developer {}
                    contributor {}
                    mailingList {}
                }
                """.trimIndent()
            )
            runner(
                "generatePomFileForSamplePublication",
                "generatePomFileForSubproject1Publication",
                "generatePomFileForSubproject2Publication"
            ).build()

            val report = resolve("build/reports/problems/problems-report.html").readText()
            assertSoftly(report) {
                this shouldContain "Publishing metadata"
                val version = System.getProperty("testGradleVersion")?.let(GradleVersion::version) ?: GradleVersion.current()
                if (version.baseVersion >= GradleVersion.version("9.9.0")) {
                    this shouldContain "Delivery"
                    this shouldContain "\"Publishing\""
                    this shouldContain "\"Invalid URL\""
                } else {
                    this shouldContain "invalid-url"
                }
                for (label in listOf(
                    "Invalid inception year (settings: inceptionYear)",
                    "Invalid URL (settings: url)",
                    "Invalid URL (settings: archive)",
                    "Invalid URL (settings: otherArchives)",
                    "Invalid URL (settings: organizationUrl)",
                    "Empty license (settings: license)",
                    "Empty developer (settings: developer)",
                    "Empty contributor (settings: contributor)",
                    "Empty mailing list (settings: mailingList)"
                )) {
                    this shouldContainOnlyOnce label
                }
                this shouldNotContain "https:/missing-host"
                this shouldContain "Use a four-digit year such as 2021."
            }
            pom("sample").value("inceptionYear") shouldBe "yesterday"
        }
    }

    "invalid shortcuts, imports and property keys are reported together without exposing arguments" {
        withProject {
            importProject(
                """
                github("https://example.org/private?token=SECRET")
                license("SECRET") { error("Invalid licenses must skip configuration") }
                fromJson(file("missing.json"))
                properties.put("bad key", "value")
                inceptionYear = "invalid"
                """.trimIndent()
            )
            assertSoftly(runner("help").buildAndFail().output) {
                this shouldContain "Invalid repository path (settings: github)"
                this shouldContain "Invalid SPDX license ID (settings: license)"
                this shouldContain "Cannot read metadata file"
                this shouldContain "Invalid XML property name (settings: bad key)"
                this shouldNotContain "SECRET"
            }
            assertSoftly(resolve("build/reports/problems/problems-report.html").readText()) {
                this shouldContain "owner/project"
                this shouldContain "license { }"
                this shouldNotContain "Invalid inception year"
                this shouldNotContain "SECRET"
            }
        }
    }

    "invalid XML property names fail with an actionable diagnostic" {
        withProject {
            resolve("settings.gradle.kts").writeText(
                """
                plugins {
                    id("jacoco-testkit-coverage")
                    id("io.hndrs.publishing-info")
                }
                publishingInfo {
                    inceptionYear = "invalid"
                    properties.put("bad key", "value")
                    properties.put("1invalid", "value")
                }
                """.trimIndent()
            )
            val result = runner("help").buildAndFail()
            result.output shouldContain "Invalid XML property name (settings: bad key)"
            assertSoftly(resolve("build/reports/problems/problems-report.html").readText()) {
                this shouldContain "\"severity\":\"ERROR\""
                this shouldContain "1invalid"
                this shouldNotContain "Invalid inception year"
                this shouldContain "Use an XML element name such as project.build.sourceEncoding."
            }
        }
    }

    "debug logging lists shared metadata and redacts private fields" {
        withProject {
            resolve("settings.gradle.kts").writeText(
                """
                plugins {
                    id("jacoco-testkit-coverage")
                    id("io.hndrs.publishing-info")
                }
                publishingInfo {
                    name = "Example library"
                    url = "https://user:secret@example.org/library?token=secret"
                    properties.put("encoding", "secretValue")
                    developer { email = "secret@example.org" }
                    license { name = "MIT" }
                }
                """.trimIndent()
            )
            val output = runner("help", "--debug").build().output
            assertSoftly(output) {
                this shouldContainOnlyOnce "[publishing-info] Shared metadata:"
                this shouldContain "    - encoding"
            }
            val summary = output.substringAfter("[publishing-info] Shared metadata:")
                .substringBefore("    - encoding")
            assertSoftly(summary) {
                this shouldContain "Name: Example library"
                this shouldContain "URL: https://example.org/library"
                this shouldContain "Licenses (1):"
                this shouldContain "    - MIT"
                this shouldContain "Properties (1):"
                this shouldNotContain "secret"
            }
        }
    }

    "identical warnings identify settings, the root and each affected project" {
        withProject {
            copySample()
            val invalidYear = "\npublishingInfo { inceptionYear = \"123\" }"
            resolve("settings.gradle.kts").appendText(invalidYear)
            for (project in listOf(this, resolve("subproject1"), resolve("subproject2"))) {
                project.resolve("build.gradle.kts").appendText(invalidYear)
            }
            runner(":help", ":subproject1:help", ":subproject2:help").build()

            val report = resolve("build/reports/problems/problems-report.html").readText()
            assertSoftly(report) {
                for (scope in listOf("settings", "root project 'sample'", ":subproject1", ":subproject2")) {
                    this shouldContainOnlyOnce "Invalid inception year ($scope: inceptionYear)"
                }
                this shouldContain "Use a four-digit year such as 2021."
            }
        }
    }

    "invalid project metadata fails validation even without a publication" {
        withProject {
            copySample()
            resolve("subproject1/build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishingInfo {
                    gitlab("team")
                    properties.put("invalid key", "value")
                }
                """.trimIndent()
            )
            val result = runner(":subproject1:help").buildAndFail()
            assertSoftly(result.output) {
                this shouldContain "Invalid XML property name (:subproject1: invalid key)"
                this shouldContain "Invalid repository path (:subproject1: gitlab)"
            }
        }
    }
})
