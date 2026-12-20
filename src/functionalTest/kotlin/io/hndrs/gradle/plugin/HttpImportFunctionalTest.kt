package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainOnlyOnce
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

internal class HttpImportFunctionalTest : StringSpec({
    "unrelated tasks never download metadata, even on a cold offline build" {
        withHttpImport { server ->
            runner("help", "--offline").build()
            runner("tasks", "--all", "--offline").build()
            runner("help").build()
            runner("help").build().output shouldContain "Reusing configuration cache"
            server.requests.get() shouldBe 0
            pomRunner().build()
            pom("library").value("name") shouldBe "Remote"
            server.requests.get() shouldBe 1
        }
    }

    "deferred imports and DSL warnings appear once each" {
        withHttpImport { server ->
            server.body = """{"contributors":[{}],"mailingLists":[{}]}"""
            resolve("settings.gradle.kts").appendText("\npublishingInfo { inceptionYear = \"bad\" }")
            pomRunner().build()
            assertSoftly(resolve("build/reports/problems/problems-report.html").readText()) {
                this shouldContainOnlyOnce "Invalid inception year (settings: inceptionYear)"
                this shouldContainOnlyOnce "Empty contributor (settings: contributor)"
                this shouldContainOnlyOnce "Empty mailing list (settings: mailingList)"
            }
        }
    }

    "list conventions survive isolation, deferred imports and project inheritance" {
        withHttpImport { server ->
            server.body = """{"licenses":[{"name":"Remote"}],"developers":[{"name":"Remote"}]}"""
            resolve("settings.gradle.kts").appendText(
                """

                publishingInfo {
                    license { name = "Settings" }
                    val defaults = licenses.get()
                    licenses.unset().convention(defaults)
                    contributor("Shared")
                }
                """.trimIndent()
            )
            resolve("module.json").writeText("""{"developers":[{"name":"File"}]}""")
            resolve("build.gradle.kts").appendText(
                """

                publishingInfo {
                    fromJson(file("module.json"))
                    val developer = project.objects.newInstance(org.gradle.api.publish.maven.MavenPomDeveloper::class.java)
                    developer.name.set("Project")
                    developers.convention(listOf(developer))
                    val contributor = project.objects.newInstance(org.gradle.api.publish.maven.MavenPomContributor::class.java)
                    contributor.name.set("Local")
                    contributors.convention(listOf(contributor))
                }
                """.trimIndent()
            )
            pomRunner().build()
            assertSoftly(pom("library")) {
                value("licenses/license/name") shouldBe "Settings"
                value("developers/developer/name") shouldBe "Project"
                value("contributors/contributor/name") shouldBe "Local"
            }
        }
    }

    "inspection resolves remote defaults and reports warnings from the downloaded metadata" {
        withHttpImport { server ->
            server.body = """{"name":"Remote library","inceptionYear":"bad"}"""
            assertSoftly(runner("publishingInfo").build().output) {
                this shouldContain "Name: Remote library"
                this shouldContain "Metadata validation: Warnings reported"
            }
            server.requests.get() shouldBe 1
        }
    }

    "shared remote metadata reaches late plugin markers and preserves explicitly empty lists" {
        withHttpImport { server ->
            server.body = """
                {
                    "name":"Remote", "licenses":[{"name":"MIT"}], "developers":[{"name":"Alex"}],
                    "contributors":[{"name":"Ignored"}], "mailingLists":[{"name":"Announcements"}]
                }
            """.trimIndent()
            resolve("settings.gradle.kts").appendText(
                "\ninclude(\"plugin\")\npublishingInfo { contributors.empty() }"
            )
            resolve("build.gradle.kts").writeText("")
            resolve("plugin").mkdir()
            resolve("plugin/build.gradle.kts").writeText(
                """
                plugins { `java-gradle-plugin`; `maven-publish` }
                tasks.getByName("publishingInfo")
                gradlePlugin {
                    plugins.create("sample") {
                        id = "org.example.sample"
                        displayName = "Sample plugin"
                        implementationClass = "org.example.SamplePlugin"
                    }
                }
                """.trimIndent()
            )
            runner("assemble", "--offline").build()
            server.requests.get() shouldBe 0
            val tasks = arrayOf(
                ":plugin:generatePomFileForPluginMavenPublication",
                ":plugin:generatePomFileForSamplePluginMarkerMavenPublication"
            )
            runner(*tasks).build()
            runner(*tasks).build().output shouldContain "Reusing configuration cache"
            assertSoftly(runner(":plugin:publishingInfo", "--offline").build().output) {
                this shouldContainOnlyOnce "Publication: pluginMaven"
                this shouldContainOnlyOnce "Publication: samplePluginMarkerMaven"
                this shouldContain "Name: Sample plugin"
            }
            server.requests.get() shouldBe 1
            val module = resolve("plugin")
            module.pom("pluginMaven").value("name") shouldBe "Remote"
            assertSoftly(module.pom("samplePluginMarkerMaven")) {
                value("name") shouldBe "Sample plugin"
                value("licenses/license/name") shouldBe "MIT"
                value("developers/developer/name") shouldBe "Alex"
                value("count(contributors/contributor)") shouldBe "0"
                value("mailingLists/mailingList/name") shouldBe "Announcements"
            }
        }
    }

    "a project import resolves once for multiple POMs and keeps mixed import precedence" {
        withHttpImport { server ->
            server.body = """{"name":"Remote","licenses":[{"name":"MIT"}],"properties":{"team":"Core"}}"""
            resolve("first.json").writeText("""{"name":"Earlier","description":"Earlier"}""")
            resolve("last.json").writeText("""{"description":"Later"}""")
            importProject(
                shared = """organization { name = "Shared" }""",
                local = """
                    fromJson(file("first.json"))
                    fromJson(uri(providers.gradleProperty("metadataUrl").get())) {
                        allowInsecureProtocol = true
                        cacheFor = java.time.Duration.ZERO
                    }
                    fromJson(file("last.json"))
                """
            )
            resolve("build.gradle.kts").appendText(
                "\npublishing.publications.register<MavenPublication>(\"other\")"
            )
            runner("help").build()
            server.requests.get() shouldBe 0
            pomRunner("generatePomFileForOtherPublication").build()
            server.requests.get() shouldBe 1
            for (publication in listOf("library", "other")) {
                assertSoftly(pom(publication)) {
                    value("name") shouldBe "Remote"
                    value("description") shouldBe "Later"
                    value("organization/name") shouldBe "Shared"
                    value("properties/team") shouldBe "Core"
                    value("licenses/license/name") shouldBe "MIT"
                }
            }
        }
    }

    "offline imports fail without a cached copy and never contact the server" {
        withHttpImport { server ->
            assertSoftly(pomRunner("--offline").buildAndFail().output) {
                this shouldContain "No cached metadata available offline"
                this shouldNotContain "Configuration cache problems found"
            }
            server.requests.get() shouldBe 0
        }
    }

    "fresh metadata is reused across configuration cache hits and offline builds" {
        withHttpImport { server ->
            pomRunner().build()
            pom("library").value("name") shouldBe "Remote"
            pomRunner().build().output shouldContain "Reusing configuration cache"
            pomRunner("--offline").build()
            server.requests.get() shouldBe 1
        }
    }

    "refresh updates both configuration cache inputs and the offline copy" {
        withHttpImport { server ->
            pomRunner().build()
            server.body = """{"name":"Updated"}"""
            pomRunner("--refresh-dependencies").build()
            pom("library").value("name") shouldBe "Updated"
            repeat(2) {
                pomRunner().build().output shouldContain "Reusing configuration cache"
                pom("library").value("name") shouldBe "Updated"
            }
            pomRunner("--offline").build()
            pom("library").value("name") shouldBe "Updated"
            server.requests.get() shouldBe 2
        }
    }

    "zero cache duration downloads on every online build but still allows offline use" {
        withHttpImport("cacheFor = java.time.Duration.ZERO") { server ->
            pomRunner().build()
            server.requests.get() shouldBe 1
            pomRunner("--offline").build()
            server.requests.get() shouldBe 1
            pomRunner().build()
            server.requests.get() shouldBe 2
        }
    }

    "a server error during refresh preserves the offline copy" {
        withHttpImport { server ->
            pomRunner().build()
            server.status = 503
            pomRunner("--refresh-dependencies").buildAndFail().output shouldContain "Metadata request returned HTTP 503"
            pomRunner("--offline").build()
            pom("library").value("name") shouldBe "Remote"
            server.requests.get() shouldBe 2
        }
    }

    "redirects are rejected without following the location" {
        withHttpImport { server ->
            server.status = 302
            pomRunner().buildAndFail().output shouldContain "Metadata request returned HTTP 302"
            server.requests.get() shouldBe 1
        }
    }

    "a successful HTTP response with invalid JSON cannot replace a valid offline copy" {
        withHttpImport { server ->
            pomRunner().build()
            server.body = "private malformed data"
            assertSoftly(pomRunner("--refresh-dependencies").buildAndFail().output) {
                this shouldContain "Invalid JSON metadata"
                this shouldNotContain "private malformed data"
            }
            resolve("build/publications/library/pom-default.xml").delete()
            pomRunner("--offline").build()
            pom("library").value("name") shouldBe "Remote"
            server.requests.get() shouldBe 2
        }
    }
})

private class MetadataEndpoint {
    val requests = AtomicInteger()
    @Volatile var status = 200
    @Volatile var body = """{"name":"Remote"}"""
}

private fun withHttpImport(options: String = "", test: File.(MetadataEndpoint) -> Unit) = withProject {
    val endpoint = MetadataEndpoint()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/metadata") { exchange ->
        endpoint.requests.incrementAndGet()
        if (endpoint.status == 302) exchange.responseHeaders.add("Location", "/metadata/redirected")
        val bytes = endpoint.body.toByteArray()
        exchange.sendResponseHeaders(endpoint.status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
    server.start()
    try {
        resolve("gradle.properties").writeText("metadataUrl=http://127.0.0.1:${server.address.port}/metadata/$name")
        importProject("""
            fromJson(uri(providers.gradleProperty("metadataUrl").get())) {
                allowInsecureProtocol = true
                $options
            }
        """)
        test(endpoint)
    } finally {
        server.stop(0)
    }
}
