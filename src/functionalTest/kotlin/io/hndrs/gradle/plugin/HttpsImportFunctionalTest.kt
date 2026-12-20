package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpsServer
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import kotlin.io.path.createTempDirectory

private const val basic = """fromJson(endpoint) { credentials(PasswordCredentials::class, "repo") }"""
private const val bearer = """fromJson(endpoint) { credentials(HttpHeaderCredentials::class, "repo") }"""
private const val custom = """fromJson(endpoint) { credentials(HttpHeaderCredentials::class, "other") }"""
private const val rejected = "-PotherAuthHeaderValue=rejected-token"

internal class HttpsImportFunctionalTest : StringSpec({
    lateinit var certificates: File
    lateinit var server: HttpsServer

    beforeSpec {
        certificates = createTempDirectory("metadata-tls-").toFile()
        server = certificates.metadataServer()
        server.start()
    }

    afterSpec {
        server.stop(0)
        certificates.deleteRecursively()
    }

    fun withHttpsImport(imports: String, test: File.() -> Unit) = withProject {
        certificates.resolve("gradle.properties").copyTo(resolve("gradle.properties"))
        resolve("gradle.properties").appendText(
            """
            metadataUrl=https://127.0.0.1:${server.address.port}/metadata/$name
            repoUsername=user
            repoPassword=pass
            repoAuthHeaderName=Authorization
            repoAuthHeaderValue=Bearer test-token
            otherAuthHeaderName=Private-Token
            otherAuthHeaderValue=other-token
            """.trimIndent()
        )
        importProject("""
            val endpoint = uri(providers.gradleProperty("metadataUrl").get())
            $imports
        """)
        test()
    }

    "downloads metadata using basic authentication" {
        withHttpsImport(basic) {
            pomRunner().build()
            pom("library").value("name") shouldBe "Basic"
        }
    }

    "downloads metadata using bearer authentication" {
        withHttpsImport(bearer) {
            pomRunner().build()
            pom("library").value("description") shouldBe "Bearer"
        }
    }

    "downloads metadata using a custom authentication header" {
        withHttpsImport(custom) {
            pomRunner().build()
            pom("library").value("organization/name") shouldBe "Private"
        }
    }

    "isolates cached metadata by credential type and identity at the same URL" {
        withHttpsImport("$basic\n$bearer\n$custom") {
            pomRunner().build()
            pomRunner("--offline").build()
            assertSoftly(pom("library")) {
                value("name") shouldBe "Basic"
                value("description") shouldBe "Bearer"
                value("organization/name") shouldBe "Private"
            }
        }
    }

    "preserves cached metadata after authentication fails during refresh" {
        withHttpsImport(custom) {
            pomRunner().build()
            pomRunner("--refresh-dependencies", rejected).buildAndFail().output shouldContain
                "Metadata request returned HTTP 401"
            resolve("build/publications/library/pom-default.xml").delete()
            pomRunner("--offline", rejected).build()
            pom("library").value("organization/name") shouldBe "Private"
        }
    }

    "authentication errors omit the rejected credential and response body" {
        withHttpsImport(custom) {
            assertSoftly(pomRunner(rejected).buildAndFail().output) {
                this shouldContain "Metadata request returned HTTP 401"
                this shouldNotContain "rejected-token"
                this shouldNotContain "confidential response"
            }
        }
    }
})
