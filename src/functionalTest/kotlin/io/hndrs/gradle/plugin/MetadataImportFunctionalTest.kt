package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

internal class MetadataImportFunctionalTest : StringSpec({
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

    "a successful HTTP response with invalid JSON cannot replace a valid offline copy" {
        withProject {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val body = AtomicReference("""{"name":"Valid"}""")
            server.createContext("/metadata") { exchange ->
                val bytes = body.get().toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                val url = "http://127.0.0.1:${server.address.port}/metadata/${this.name}"
                importProject("""fromJson(uri("$url")) { allowInsecureProtocol = true }""")
                val task = "generatePomFileForLibraryPublication"
                runner(task).build()
                body.set("private malformed data")
                assertSoftly(runner(task, "--refresh-dependencies").buildAndFail().output) {
                    this shouldContain "Invalid JSON metadata"
                    this shouldNotContain "private malformed data"
                }
                resolve("build/publications/library/pom-default.xml").delete()
                runner(task, "--offline").build()
                pom("library").value("name") shouldBe "Valid"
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
})
