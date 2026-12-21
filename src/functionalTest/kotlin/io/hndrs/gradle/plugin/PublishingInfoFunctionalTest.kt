package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainOnlyOnce
import io.kotest.matchers.string.shouldNotContain
import org.w3c.dom.Document

internal class PublishingInfoFunctionalTest : StringSpec({
    "optional project fields inherit shared metadata until their providers supply values" {
        withProject {
            importProject(
                shared = """
                    organization("Shared")
                    github("example/library")
                """,
                local = """
                    organization { name.set(providers.gradleProperty("company")) }
                    scm { url.set(providers.gradleProperty("repositoryUrl")) }
                """
            )
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("organization/name") shouldBe "Shared"
                value("scm/url") shouldBe "https://github.com/example/library"
            }

            pomRunner("--offline", "-Pcompany=Local", "-PrepositoryUrl=https://example.org").build()
            assertSoftly(pom("library")) {
                value("organization/name") shouldBe "Local"
                value("scm/url") shouldBe "https://example.org"
            }
        }
    }

    "absent collection providers inherit defaults while an explicit empty list clears them" {
        withProject {
            importProject(
                shared = """
                    license("MIT")
                    properties.put("team", "shared")
                """,
                local = """
                    licenses.set(providers.gradleProperty("clearLicenses").map {
                        emptyList<org.gradle.api.publish.maven.MavenPomLicense>()
                    })
                    properties.set(providers.gradleProperty("team").map { mapOf("team" to it) })
                """
            )
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("licenses/license/name") shouldBe "MIT License"
                value("properties/team") shouldBe "shared"
            }

            pomRunner("--offline", "-PclearLicenses=true", "-Pteam=local").build()
            assertSoftly(pom("library")) {
                value("count(licenses/license)") shouldBe "0"
                value("properties/team") shouldBe "local"
            }
        }
    }

    "missing optional collections keep people and mailing lists in the POM" {
        withProject {
            importProject("""
                val roles = providers.gradleProperty("role").map { setOf(it) }
                val details = providers.gradleProperty("team").map { mapOf("team" to it) }
                developer("Alex") {
                    this.roles.set(roles)
                    properties.set(details)
                }
                contributor("Sam") {
                    this.roles.set(roles)
                    properties.set(details)
                }
                mailingList {
                    name.set("Users")
                    otherArchives.set(providers.gradleProperty("archive").map { setOf(it) })
                }
            """)
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("developers/developer/name") shouldBe "Alex"
                value("contributors/contributor/name") shouldBe "Sam"
                value("mailingLists/mailingList/name") shouldBe "Users"
                value("count(//roles | //otherArchives | //properties)") shouldBe "0"
            }
        }
    }

    "shortcut blocks customize a single entry and preserve the other supplied fields" {
        withProject {
            importProject("""
                license("MIT") {
                    distribution = "repo"
                    url = "https://example.org/license"
                }
                developer("Alex", id = "alex") {
                    roles.add("maintainer")
                    organization = "Example"
                }
                contributor("Pat") { url = "https://example.org/pat" }
            """)
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("count(licenses/license)") shouldBe "1"
                value("licenses/license/name") shouldBe "MIT License"
                value("licenses/license/url") shouldBe "https://example.org/license"
                value("licenses/license/distribution") shouldBe "repo"
                value("count(developers/developer)") shouldBe "1"
                value("developers/developer/name") shouldBe "Alex"
                value("developers/developer/id") shouldBe "alex"
                value("developers/developer/roles/role") shouldBe "maintainer"
                value("developers/developer/organization") shouldBe "Example"
                value("count(contributors/contributor)") shouldBe "1"
                value("contributors/contributor/name") shouldBe "Pat"
                value("contributors/contributor/url") shouldBe "https://example.org/pat"
            }
            pomRunner("--offline").build().output shouldContain "Reusing configuration cache"
        }
    }

    "repository and people shortcuts generate POM defaults with project overrides" {
        withProject {
            importProject(
                shared = """
                    github("example/library")
                    organization("Example", "https://example.org/company")
                    license("MIT")
                    developer("Alex", "alex@example.org", id = "alex")
                    contributor("Pat")
                    scm { tag = "v1" }
                """,
                local = """
                    url = "https://example.org"
                    gitlab("example/team/module")
                    organization("Module team")
                """
            )
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("url") shouldBe "https://example.org"
                value("count(organization)") shouldBe "1"
                value("organization/name") shouldBe "Module team"
                value("organization/url") shouldBe "https://example.org/company"
                value("scm/url") shouldBe "https://gitlab.com/example/team/module"
                value("scm/connection") shouldBe "scm:git:https://gitlab.com/example/team/module.git"
                value("scm/developerConnection") shouldBe "scm:git:ssh://git@gitlab.com/example/team/module.git"
                value("scm/tag") shouldBe "v1"
                value("licenses/license/name") shouldBe "MIT License"
                value("licenses/license/url") shouldBe "https://spdx.org/licenses/MIT.html"
                value("developers/developer/name") shouldBe "Alex"
                value("developers/developer/email") shouldBe "alex@example.org"
                value("developers/developer/id") shouldBe "alex"
                value("contributors/contributor/name") shouldBe "Pat"
            }
            pomRunner("--offline").build().output shouldContain "Reusing configuration cache"
        }
    }

    "a standalone project applies its metadata to every Maven publication" {
        withProject {
            resolve("settings.gradle.kts").writeText(
                """
                plugins {
                    id("jacoco-testkit-coverage")
                    id("io.hndrs.publishing-info")
                }
                rootProject.name = "standalone"
                publishingInfo {
                    name = "Tools & Utilities"
                    description = providers.provider { "A standalone project" }
                }
                """.trimIndent()
            )
            resolve("build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing {
                    publications {
                        create<MavenPublication>("first")
                        register<MavenPublication>("second")
                    }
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

    "the isolated sample uses settings metadata and project defaults even after configuration cache reuse" {
        withProject {
            copySample()
            val build = runner(
                "build",
                "--info",
                "generatePomFileForSamplePublication",
                "generatePomFileForSubproject1Publication",
                "generatePomFileForSubproject2Publication"
            )
            assertSoftly(build.build().output) {
                this shouldContainOnlyOnce "[publishing-info] Configuring shared Maven publishing metadata"
                this shouldContainOnlyOnce "[publishing-info] Configured publication 'sample' in project ':'"
                this shouldContainOnlyOnce "[publishing-info] Configured publication 'subproject1' in project ':subproject1'"
                this shouldContainOnlyOnce "[publishing-info] Configured publication 'subproject2' in project ':subproject2'"
                this shouldNotContain "[publishing-info] Shared metadata:"
            }
            // Force fresh XML generation from the cached configuration.
            for (module in listOf(this, resolve("subproject1"), resolve("subproject2"))) {
                module.resolve("build/publications").deleteRecursively()
            }
            assertSoftly(build.build().output) {
                this shouldContain "Configuration cache entry reused."
                this shouldNotContain "[publishing-info]"
            }

            pom("sample").checkSampleMetadata("sample")
            resolve("subproject1").pom("subproject1").checkSampleMetadata("subproject1")
            resolve("subproject2").pom("subproject2").checkSampleMetadata("subproject2")
        }
    }

    "project metadata overrides shared defaults for eager and lazy publications only in that project" {
        withProject {
            copySample()
            resolve("settings.gradle.kts").appendText(
                "\npublishingInfo { properties.put(\"shared\", \"inherited\") }"
            )
            resolve("subproject1/build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing.publications.create<MavenPublication>("first") {
                    pom {
                        name = "Explicit"
                        properties.put("encoding", "ASCII")
                        licenses { license { name = "Extra" } }
                    }
                }
                publishingInfo {
                    name = "Local"
                    description = providers.provider { "Local description" }
                    url = "https://example.org/module"
                    inceptionYear = "2024"
                    organization { name = "Module team" }
                    issueManagement { system = "Local tracker" }
                    ciManagement { url = "https://example.org/builds" }
                    scm { tag = "v2" }
                    properties.put("encoding", "UTF-8")
                    properties.put("project.build.sourceEncoding", "UTF-16")
                    license { name = "Apache-2.0" }
                    license { name = "BSD" }
                    developer { id = "local" }
                    contributors.empty()
                    mailingLists.empty()
                }
                publishing.publications.register<MavenPublication>("second")
                """.trimIndent()
            )
            val build = runner(
                ":subproject1:generatePomFileForFirstPublication",
                ":subproject1:generatePomFileForSecondPublication",
                ":subproject2:generatePomFileForSubproject2Publication"
            )
            build.build()
            val module = resolve("subproject1")
            module.resolve("build/publications").deleteRecursively()
            build.build().output shouldContain "Configuration cache entry reused."
            assertSoftly(module.pom("first")) {
                value("name") shouldBe "Explicit"
                value("properties/encoding") shouldBe "ASCII"
                value("count(licenses/license)") shouldBe "3"
                value("count(licenses/license[name='Extra'])") shouldBe "1"
            }
            assertSoftly(module.pom("second")) {
                value("name") shouldBe "Local"
                value("properties/encoding") shouldBe "UTF-8"
                value("count(licenses/license)") shouldBe "2"
            }
            for (publication in listOf("first", "second")) {
                assertSoftly(module.pom(publication)) {
                    value("description") shouldBe "Local description"
                    value("url") shouldBe "https://example.org/module"
                    value("inceptionYear") shouldBe "2024"
                    value("organization/name") shouldBe "Module team"
                    value("organization/url") shouldBe "https://example.org"
                    value("issueManagement/system") shouldBe "Local tracker"
                    value("issueManagement/url") shouldBe "https://github.com/hndrs/gradle-publishing-info-plugin/issues"
                    value("ciManagement/system") shouldBe "GitHub Actions"
                    value("ciManagement/url") shouldBe "https://example.org/builds"
                    value("scm/tag") shouldBe "v2"
                    value("scm/url") shouldBe "https://github.com/hndrs/gradle-publishing-info-plugin"
                    value("properties/project.build.sourceEncoding") shouldBe "UTF-16"
                    value("properties/shared") shouldBe "inherited"
                    value("count(licenses/license[name='Apache-2.0' or name='BSD'])") shouldBe "2"
                    value("count(developers/developer)") shouldBe "1"
                    value("developers/developer/id") shouldBe "local"
                    value("count(contributors/contributor | mailingLists/mailingList)") shouldBe "0"
                }
            }
            resolve("subproject2").pom("subproject2").checkSampleMetadata("subproject2")
        }
    }

    "publication overrides work even when the root does not publish" {
        withProject {
            copySample()
            resolve("build.gradle.kts").writeText(
                """
                check(extensions.findByName("publishingInfo") == null)
                check(!pluginManager.hasPlugin("maven-publish"))
                """.trimIndent()
            )
            resolve("subproject2/build.gradle.kts").writeText("plugins { `maven-publish` }")
            resolve("subproject1/build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing.publications.register<MavenPublication>("library") {
                    pom {
                        name = "Publication"
                        properties.put("project.build.sourceEncoding", "US-ASCII")
                        issueManagement { url = "https://example.org/issues" }
                        ciManagement { system = "Custom CI" }
                        url = "https://example.org/library"
                        organization { name = "Publisher" }
                        scm { connection = "scm:git:local" }
                        licenses { license { name = "Additional license" } }
                    }
                }
                """.trimIndent()
            )
            runner("help", ":subproject1:generatePomFileForLibraryPublication").build()
            assertSoftly(resolve("subproject1").pom("library")) {
                value("name") shouldBe "Publication"
                value("properties/project.build.sourceEncoding") shouldBe "US-ASCII"
                value("issueManagement/url") shouldBe "https://example.org/issues"
                value("ciManagement/system") shouldBe "Custom CI"
                value("url") shouldBe "https://example.org/library"
                value("organization/name") shouldBe "Publisher"
                value("scm/connection") shouldBe "scm:git:local"
                value("inceptionYear") shouldBe "2021"
                value("count(licenses/license)") shouldBe "2"
                value("count(licenses/license[name='Additional license'])") shouldBe "1"
            }
        }
    }

    "nested settings support repeated entries and optional Maven fields" {
        withProject {
            resolve("settings.gradle.kts").writeText(
                """
                plugins {
                    id("jacoco-testkit-coverage")
                    id("io.hndrs.publishing-info")
                }
                rootProject.name = "library"
                publishingInfo {
                    mailingList { name = "First" }
                    mailingList { name = "Second" }
                    license { name = "MIT" }
                    license { name = "Apache-2.0" }
                    developer {
                        id = "maintainer"
                        roles.add("Owner")
                    }
                    developer { id = "reviewer" }
                    contributor { name = "Contributor" }
                    scm { developerConnection = "scm:git:local" }
                }
                """.trimIndent()
            )
            resolve("build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing.publications.create<MavenPublication>("library")
                """.trimIndent()
            )
            runner("generatePomFileForLibraryPublication").build().output shouldNotContain "[publishing-info]"
            assertSoftly(pom("library")) {
                value("mailingLists/mailingList[1]/name") shouldBe "First"
                value("mailingLists/mailingList[2]/name") shouldBe "Second"
                value("licenses/license[1]/name") shouldBe "MIT"
                value("licenses/license[2]/name") shouldBe "Apache-2.0"
                value("developers/developer[1]/roles/role") shouldBe "Owner"
                value("developers/developer[2]/id") shouldBe "reviewer"
                value("count(developers/developer/email | contributors/contributor/email)") shouldBe "0"
                value("scm/developerConnection") shouldBe "scm:git:local"
            }
        }
    }

    "empty settings use the project name and late description without empty metadata blocks" {
        withProject {
            resolve("settings.gradle.kts").writeText(
                """
                plugins {
                    id("jacoco-testkit-coverage")
                    id("io.hndrs.publishing-info")
                }
                rootProject.name = "library"
                """.trimIndent()
            )
            resolve("build.gradle.kts").writeText(
                """
                plugins { `maven-publish` }
                publishing.publications.create<MavenPublication>("library")
                description = "Late description"
                """.trimIndent()
            )
            runner("generatePomFileForLibraryPublication").build().output shouldNotContain "[publishing-info]"
            assertSoftly(pom("library")) {
                value("name") shouldBe "library"
                value("description") shouldBe "Late description"
                value("count(properties | issueManagement | ciManagement | mailingLists)") shouldBe "0"
                value("count(licenses | developers | contributors | organization | scm)") shouldBe "0"
            }
        }
    }
})

private fun Document.checkSampleMetadata(expectedName: String) {
    val repository = "https://github.com/hndrs/gradle-publishing-info-plugin"
    assertSoftly(this) {
        value("name") shouldBe expectedName
        value("description") shouldBe "Sample module: $expectedName"
        value("url") shouldBe repository
        value("inceptionYear") shouldBe "2021"
        value("properties/project.build.sourceEncoding") shouldBe "UTF-8"
        value("issueManagement/system") shouldBe "GitHub"
        value("issueManagement/url") shouldBe "$repository/issues"
        value("ciManagement/system") shouldBe "GitHub Actions"
        value("ciManagement/url") shouldBe "$repository/actions"
        value("mailingLists/mailingList/name") shouldBe "Developers"
        value("mailingLists/mailingList/subscribe") shouldBe "developers-subscribe@example.org"
        value("mailingLists/mailingList/unsubscribe") shouldBe "developers-unsubscribe@example.org"
        value("mailingLists/mailingList/post") shouldBe "developers@example.org"
        value("mailingLists/mailingList/archive") shouldBe "https://example.org/archive"
        value("mailingLists/mailingList/otherArchives/otherArchive") shouldBe "https://example.org/older"
        value("organization/name") shouldBe "Example"
        value("organization/url") shouldBe "https://example.org"
        value("scm/url") shouldBe repository
        value("scm/connection") shouldBe "scm:git:$repository.git"
        value("scm/developerConnection") shouldBe "scm:git:ssh://git@github.com/hndrs/gradle-publishing-info-plugin.git"
        value("count(licenses/license)") shouldBe "1"
        value("licenses/license/name") shouldBe "MIT License"
        value("licenses/license/url") shouldBe "$repository/blob/main/LICENSE"
        value("count(developers/developer)") shouldBe "1"
        value("developers/developer/id") shouldBe "alex"
        value("developers/developer/name") shouldBe "Alex Smith"
        value("developers/developer/email") shouldBe "alex@example.org"
        value("count(contributors/contributor)") shouldBe "1"
        value("contributors/contributor/name") shouldBe "Sam Lee"
        value("contributors/contributor/email") shouldBe "sam@example.org"
    }
}
