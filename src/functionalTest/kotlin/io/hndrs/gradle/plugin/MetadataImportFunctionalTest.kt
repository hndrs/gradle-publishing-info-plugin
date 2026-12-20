package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

internal class MetadataImportFunctionalTest : StringSpec({
    "replacement lists preserve repeated entries and publication additions" {
        withProject {
            importProject(
                shared = """
                    license("Apache-2.0")
                    developer("Shared")
                    contributor("Shared")
                    mailingList { name = "Shared" }
                """,
                local = """
                    fromJson(file("metadata.json"))
                    license("MIT")
                    license("MIT")
                    contributor("Pat")
                    contributor("Pat")
                """
            )
            resolve("metadata.json").writeText(
                """
                {
                    "licenses": [{"name":"Ignored"}],
                    "developers": [{"name":"Alex"},{"name":"Lee"},{"name":"Alex"}],
                    "contributors": [],
                    "mailingLists": [{"name":"News"},{"name":"News"}]
                }
                """.trimIndent()
            )
            resolve("build.gradle.kts").appendText(
                """

                publishing.publications.named<MavenPublication>("library") {
                    pom.contributors { contributor { name = "Pat" } }
                }
                publishing.publications.register<MavenPublication>("second")
                """.trimIndent()
            )
            pomRunner("generatePomFileForSecondPublication").build()
            for (publication in listOf("library", "second")) {
                assertSoftly(pom(publication)) {
                    value("count(licenses/license)") shouldBe "2"
                    value("count(licenses/license[name='MIT License'])") shouldBe "2"
                    value("count(developers/developer)") shouldBe "3"
                    value("developers/developer[1]/name") shouldBe "Alex"
                    value("developers/developer[2]/name") shouldBe "Lee"
                    value("developers/developer[3]/name") shouldBe "Alex"
                    val expected = if (publication == "library") "3" else "2"
                    value("count(contributors/contributor)") shouldBe expected
                    value("count(contributors/contributor[name='Pat'])") shouldBe expected
                    value("count(mailingLists/mailingList)") shouldBe "2"
                    value("count(mailingLists/mailingList[name='News'])") shouldBe "2"
                }
            }
        }
    }

    "YAML and JSON share precedence, project overrides and configuration cache invalidation" {
        withProject {
            importProject(
                shared = """
                    fromJson(file("company.json"))
                    fromYaml(file("library.yml"))
                """,
                local = """
                    fromYaml(file("project"))
                    organization { name = "Project" }
                """
            )
            resolve("company.json").writeText(
                """{"name":"Company","organization":{"url":"https://example.org"},"licenses":[{"name":"MIT"}]}"""
            )
            val library = resolve("library.yml")
            library.writeText(
                """
                name: Library
                inceptionYear: "2021"
                licenses: []
                developers:
                  - id: alice
                    roles: [maintainer]
                """.trimIndent()
            )
            resolve("project").writeText("organization: {name: Team}\ndescription: Local")
            val task = "generatePomFileForLibraryPublication"
            runner(task).build()
            assertSoftly(pom("library")) {
                value("name") shouldBe "Library"
                value("description") shouldBe "Local"
                value("inceptionYear") shouldBe "2021"
                value("organization/name") shouldBe "Project"
                value("organization/url") shouldBe "https://example.org"
                value("count(licenses/license)") shouldBe "0"
                value("developers/developer/id") shouldBe "alice"
                value("developers/developer/roles/role") shouldBe "maintainer"
            }
            runner(task).build().output shouldContain "Reusing configuration cache"
            library.writeText("name: Changed")
            runner(task).build()
            pom("library").value("name") shouldBe "Changed"
        }
    }

    "missing credentials fail before connecting and keep secrets out of diagnostics" {
        withProject {
            importProject("""
                fromJson(uri("https://example.invalid/basic")) { credentials(PasswordCredentials::class, "basicRepo") }
                fromJson(uri("https://example.invalid/header")) { credentials(HttpHeaderCredentials::class, "headerRepo") }
            """)
            resolve("gradle.properties").writeText("basicRepoPassword=SECRET\nheaderRepoAuthHeaderValue=SECRET")
            runner("help").build()
            assertSoftly(pomRunner().buildAndFail().output) {
                this shouldContain "Missing metadata credentials (settings: import 1"
                this shouldContain "Missing metadata credentials (settings: import 2"
                this shouldNotContain "SECRET"
            }
        }
    }

    "unsafe URLs fail before a request is sent" {
        withProject {
            importProject("""
                fromJson(uri("https://example.org/info.json")) { cacheFor = java.time.Duration.ofHours(-1) }
                fromJson(uri("http://example.org/info.json"))
                fromJson(uri("https://user:SECRET@example.org/metadata"))
                fromJson(uri("http://example.org/header")) {
                    allowInsecureProtocol = true
                    credentials(HttpHeaderCredentials::class, "privateRepo")
                }
                fromJson(uri("http://example.org/private")) {
                    allowInsecureProtocol = true
                    credentials(PasswordCredentials::class, "privateRepo")
                }
            """)
            assertSoftly(runner("help").buildAndFail().output) {
                this shouldContain "Expected a non-negative cache duration"
                this shouldContain "Use HTTPS for remote metadata"
                this shouldContain "Expected a metadata URL without credentials"
                this shouldNotContain "SECRET"
            }
        }
    }

    "JSON imports respect DSL values, list replacement and per-project overrides" {
        withProject {
            importProject(
                """
                name = "DSL"
                properties.put("team", "DSL")
                fromJson(file("base.json"))
                fromJson(file("company.json"))
                """,
                """
                fromJson(file("project.json"))
                organization { name = "Local" }
                contributors.empty()
                """
            )
            resolve("base.json").writeText(
                """
                {
                  "name":"File", "description":"first", "organization":{"url":"https://example.org"},
                  "properties":{"team":"base","retained":"yes"},
                  "licenses":[{"name":"old"}], "contributors":[{"name":"shared"}],
                  "scm":{"tag":"v1"}, "issueManagement":{"system":"Issues"}, "ciManagement":{"system":"CI"}
                }
                """.trimIndent()
            )
            val company = resolve("company.json")
            company.writeText(
                """
                {
                  "description":"second", "licenses":[{"name":"MIT"}],
                  "organization":{"url":null}, "properties":null, "scm":null,
                  "developers":[{"id":"alice","roles":["maintainer"],"properties":{"team":"build"}}],
                  "mailingLists":[{"name":"Announcements"}]
                }
                """.trimIndent()
            )
            resolve("project.json").writeText(
                """
                {
                  "description":null, "licenses":null, "organization":{"name":"Project","url":null},
                  "properties":{"module":"core"},
                  "contributors":[{"name":"replaced"}], "scm":{"url":"https://example.org/git"}
                }
                """.trimIndent()
            )
            val task = "generatePomFileForLibraryPublication"
            runner(task).build()
            assertSoftly(pom("library")) {
                value("name") shouldBe "DSL"
                value("description") shouldBe "second"
                value("organization/name") shouldBe "Local"
                value("organization/url") shouldBe "https://example.org"
                value("properties/team") shouldBe "DSL"
                value("properties/retained") shouldBe "yes"
                value("properties/module") shouldBe "core"
                value("licenses/license/name") shouldBe "MIT"
                value("count(licenses/license)") shouldBe "1"
                value("count(contributors/contributor)") shouldBe "0"
                value("developers/developer/id") shouldBe "alice"
                value("developers/developer/roles/role") shouldBe "maintainer"
                value("developers/developer/properties/team") shouldBe "build"
                value("mailingLists/mailingList/name") shouldBe "Announcements"
                value("scm/tag") shouldBe "v1"
                value("scm/url") shouldBe "https://example.org/git"
                value("issueManagement/system") shouldBe "Issues"
                value("ciManagement/system") shouldBe "CI"
            }
            runner(task).build().output shouldContain "Reusing configuration cache"
            company.writeText("""{"description":null}""")
            runner(task).build()
            pom("library").value("description") shouldBe "first"
        }
    }

    "invalid imports report all affected sources without dumping input" {
        withProject {
            importProject("""
                fromJson(file("missing.json"))
                fromJson(file("invalid.json"))
                fromYaml(file("invalid.yml"))
            """)
            resolve("invalid.yml").writeText("name: [SECRET")
            resolve("invalid.json").writeText("""{"typo":"SECRET"}""")
            assertSoftly(runner("help").buildAndFail().output) {
                this shouldContain "Cannot read metadata file"
                this shouldContain "Invalid JSON metadata"
                this shouldContain "Invalid YAML metadata"
                this shouldNotContain "SECRET"
            }
        }
    }
})
