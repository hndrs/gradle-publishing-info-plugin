package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

internal class HttpsImportFunctionalTest : StringSpec({
    "HTTPS imports isolate credentials by type and identity and preserve offline data after a rejected refresh" {
        withProject {
            val server = metadataServer()
            server.createContext("/metadata") { exchange ->
                val headers = exchange.requestHeaders
                val metadata = when {
                    headers.getFirst("Authorization") == "Basic dXNlcjpwYXNz" -> """{"name":"Basic"}"""
                    headers.getFirst("Authorization") == "Bearer test-token" -> """{"description":"Bearer"}"""
                    headers.getFirst("Private-Token") == "other-token" -> """{"organization":{"name":"Private"}}"""
                    else -> null
                }
                val bytes = (metadata ?: "confidential response").toByteArray()
                exchange.sendResponseHeaders(if (metadata == null) 401 else 200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                importProject("""
                    val endpoint = uri("https://127.0.0.1:${server.address.port}/metadata/${this.name}")
                    fromJson(endpoint) { credentials(PasswordCredentials::class, "repo") }
                    fromJson(endpoint) { credentials(HttpHeaderCredentials::class, "repo") }
                    fromJson(endpoint) { credentials(HttpHeaderCredentials::class, "other") }
                """)
                resolve("gradle.properties").appendText(
                    """
                    repoUsername=user
                    repoPassword=pass
                    repoAuthHeaderName=Authorization
                    repoAuthHeaderValue=Bearer test-token
                    otherAuthHeaderName=Private-Token
                    otherAuthHeaderValue=other-token
                    """.trimIndent()
                )
                val task = "generatePomFileForLibraryPublication"
                runner(task).build()
                assertSoftly(pom("library")) {
                    value("name") shouldBe "Basic"
                    value("description") shouldBe "Bearer"
                    value("organization/name") shouldBe "Private"
                }

                val failure = runner(task, "--refresh-dependencies", "-PotherAuthHeaderValue=rejected-token").buildAndFail()
                assertSoftly(failure.output) {
                    this shouldContain "Metadata request returned HTTP 401"
                    this shouldNotContain "rejected-token"
                    this shouldNotContain "confidential response"
                }
                resolve("build/publications/library/pom-default.xml").delete()
                runner(task, "--offline").build()
                pom("library").value("organization/name") shouldBe "Private"
            } finally {
                server.stop(0)
            }
        }
    }
})
