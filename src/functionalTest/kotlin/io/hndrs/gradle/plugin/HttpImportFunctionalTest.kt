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

internal class HttpImportFunctionalTest : StringSpec({
    "offline imports fail without a cached copy and never contact the server" {
        withHttpImport { server ->
            pomRunner("--offline").buildAndFail().output shouldContain "No cached metadata available offline"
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
