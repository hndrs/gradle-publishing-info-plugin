package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testfixtures.ProjectBuilder

internal class PublishingInfoSummaryTest : StringSpec({
    fun newInfo() = ProjectBuilder.builder().build().objects.newInstance(PublishingInfoExtension::class.java)

    "missing fields and empty lists are explicit" {
        assertSoftly(newInfo().metadataSummary()) {
            this shouldContain "Name: <unset>"
            this shouldContain "URL: <unset>"
            this shouldContain "Developer connection: <unset>"
            this shouldContain "Licenses (0):"
            this shouldContain "Properties (0):"
        }
    }

    "the summary lists shared settings in declaration order without exposing credentials or email fields" {
        val info = newInfo().apply {
            name.set("Example")
            description.set("First\nsecond")
            inceptionYear.set("2021")
            url.set("https://user:secret@example.org:8080/a%20b?token=secret#secret")
            organization {
                name.set("Example Org")
                url.set("https://example.org")
            }
            scm {
                url.set("https://example.org/repo")
                connection.set("scm:git:secret")
                developerConnection.set("scm:git:secret")
                tag.set("v1")
            }
            issueManagement {
                system.set("Issues")
                url.set("https://example.org/issues")
            }
            ciManagement {
                system.set("CI")
                url.set("https://example.org/ci")
            }
            license { name.set("MIT") }
            license { name.set("Apache-2.0") }
            developer {
                id.set("dev")
                name.set("Ignored")
                email.set("secret@example.org")
            }
            developer {
                id.set(" ")
                name.set("Alex")
            }
            developer { id.set("secret@example.org") }
            contributor { name.set("Sam") }
            mailingList { name.set("Users") }
            properties.put("encoding", "secret")
        }
        info.metadataSummary() shouldBe """
            Shared metadata:
              Name: Example
              Description: First second
              Inception year: 2021
              URL: https://example.org:8080/a%20b
              Organization:
                Name: Example Org
                URL: https://example.org
              SCM:
                URL: https://example.org/repo
                Connection: configured
                Developer connection: configured
                Tag: v1
              Issue management:
                System: Issues
                URL: https://example.org/issues
              CI management:
                System: CI
                URL: https://example.org/ci
              Licenses (2):
                - MIT
                - Apache-2.0
              Developers (3):
                - dev
                - Alex
                - <redacted>
              Contributors (1):
                - Sam
              Mailing lists (1):
                - Users
              Properties (1):
                - encoding
        """.trimIndent()
    }

    "malformed and unsupported URLs are never echoed" {
        val info = newInfo().apply {
            url.set("invalid secret")
            organization { url.set("ssh://secret.example.org") }
            scm { url.set("mailto:secret@example.org") }
            issueManagement { url.set("https://example.org/secret%40example.org") }
            ciManagement { url.set("http://example.org") }
            description.set("https://example.org?token=secret")
        }
        assertSoftly(info.metadataSummary()) {
            this shouldContain "URL: <redacted>"
            this shouldContain "URL: http://example.org"
            this shouldNotContain "secret"
        }
    }
})
