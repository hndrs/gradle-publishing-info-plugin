package io.hndrs.gradle.plugin.imports

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.gradle.api.credentials.AwsCredentials
import org.gradle.api.credentials.PasswordCredentials

internal class MetadataCredentialsTest : StringSpec({
    "password credentials produce a Basic authorization header" {
        AuthenticationScheme.BASIC.header("user", "pass") shouldBe ("Authorization" to "Basic dXNlcjpwYXNz")
    }

    "header credentials preserve the supplied authentication scheme and header name" {
        AuthenticationScheme.HEADER.header("Authorization", "Bearer token") shouldBe ("Authorization" to "Bearer token")
        AuthenticationScheme.HEADER.header("PRIVATE-TOKEN", "token") shouldBe ("PRIVATE-TOKEN" to "token")
    }

    "invalid headers are rejected without exposing the credentials" {
        for ((name, value) in listOf("Bad Header" to "secret", "Authorization" to "secret\r\nX-Test: value")) {
            shouldThrow<MetadataImportException> {
                AuthenticationScheme.HEADER.header(name, value)
            }.message shouldBe "Invalid metadata authentication header"
        }
    }

    "credential configuration requires a supported type and a non-blank identity" {
        val options = RemoteMetadata()
        shouldThrow<IllegalArgumentException> { options.credentials(AwsCredentials::class, "repo") }
        shouldThrow<IllegalArgumentException> { options.credentials(PasswordCredentials::class.java, " ") }
    }
})
