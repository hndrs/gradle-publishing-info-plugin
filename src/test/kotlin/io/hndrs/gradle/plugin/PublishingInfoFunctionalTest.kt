package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainOnlyOnce
import io.kotest.matchers.string.shouldNotContain
import org.gradle.util.GradleVersion
import org.w3c.dom.Document
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

internal class PublishingInfoFunctionalTest : StringSpec({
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

    "remote imports pick up changed metadata on refresh and reuse it offline" {
        withProject {
            val requests = AtomicInteger()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/metadata") { exchange ->
                val name = if (requests.incrementAndGet() == 1) "Remote" else "Updated"
                val body = """{"name":"$name"}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/redirect") { exchange ->
                exchange.responseHeaders.add("Location", "/metadata")
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            server.start()
            try {
                val url = "http://127.0.0.1:${server.address.port}/metadata/${this.name}"
                importProject("""
                    fromJson(uri("$url")) {
                        allowInsecureProtocol = true
                    }
                """)
                fun pomRunner(vararg options: String) =
                    runner("generatePomFileForLibraryPublication", *options, buildCache = true, configurationCache = true)

                pomRunner("--offline").buildAndFail().output shouldContain "No cached metadata available offline"
                requests.get() shouldBe 0
                pomRunner().build()
                pom("library").value("name") shouldBe "Remote"
                pomRunner().build().output shouldContain "Reusing configuration cache"
                pomRunner("--offline").build()
                requests.get() shouldBe 1
                pomRunner("--refresh-dependencies").build()
                pom("library").value("name") shouldBe "Updated"
                repeat(2) {
                    pomRunner().build().output shouldContain "Reusing configuration cache"
                    pom("library").value("name") shouldBe "Updated"
                    requests.get() shouldBe 2
                }
                pomRunner("--offline").build()
                pom("library").value("name") shouldBe "Updated"
                requests.get() shouldBe 2
                importProject("""
                    fromJson(uri("$url")) {
                        allowInsecureProtocol = true
                        cacheFor = java.time.Duration.ZERO
                    }
                """)
                pomRunner().build()
                requests.get() shouldBe 3
                pomRunner("--offline").build()
                requests.get() shouldBe 3
                pomRunner().build()
                requests.get() shouldBe 4
                server.removeContext("/metadata")
                server.createContext("/metadata") { exchange ->
                    exchange.sendResponseHeaders(503, -1)
                    exchange.close()
                }
                pomRunner("--refresh-dependencies").buildAndFail().output shouldContain "Metadata request returned HTTP 503"
                pomRunner("--offline").build()
                pom("library").value("name") shouldBe "Updated"

                importProject("""
                    fromJson(uri("http://127.0.0.1:${server.address.port}/redirect")) { allowInsecureProtocol = true }
                """)
                pomRunner().buildAndFail().output shouldContain "Metadata request returned HTTP 302"
                requests.get() shouldBe 4
            } finally {
                server.stop(0)
            }
        }
    }

    "missing credentials fail before connecting and keep secrets out of diagnostics" {
        withProject {
            importProject("""
                fromJson(uri("https://example.invalid/basic")) { credentials(PasswordCredentials::class, "basicRepo") }
                fromJson(uri("https://example.invalid/header")) { credentials(HttpHeaderCredentials::class, "headerRepo") }
            """)
            resolve("gradle.properties").writeText("basicRepoPassword=SECRET\nheaderRepoAuthHeaderValue=SECRET")
            assertSoftly(runner("help").buildAndFail().output) {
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
                    "Empty developer (settings: developer)"
                )) {
                    this shouldContainOnlyOnce label
                }
                this shouldNotContain "https:/missing-host"
                this shouldContain "Use a four-digit year such as 2021."
            }
            pom("sample").value("inceptionYear") shouldBe "yesterday"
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
                    value("organization/url") shouldBe "https://yourdomain.com"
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
                    properties.put("invalid key", "value")
                }
                """.trimIndent()
            )
            val result = runner(":subproject1:help").buildAndFail()
            result.output shouldContain "Invalid XML property name (:subproject1: invalid key)"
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

private fun File.copySample() {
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
        value("contributors/contributor/name") shouldBe "Contributor Name"
        value("contributors/contributor/email") shouldBe "contributor@example.org"
    }
}
