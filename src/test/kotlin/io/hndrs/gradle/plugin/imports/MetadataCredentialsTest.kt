package io.hndrs.gradle.plugin.imports

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.gradle.api.credentials.AwsCredentials
import org.gradle.api.credentials.PasswordCredentials

internal class MetadataCredentialsTest : StringSpec({
    "password credentials produce a Basic authorization header" {
        basicAuthorization("user", "pass") shouldBe "Basic dXNlcjpwYXNz"
    }

    "blank credentials fail when a request needs them" {
        shouldThrow<MetadataImportException> { validateHeader("Authorization", basicAuthorization("", "pass")) }
        shouldThrow<MetadataImportException> { validateHeader("", "token") }
    }

    "invalid headers are rejected without exposing the credentials" {
        for ((name, value) in listOf("Bad Header" to "secret", "Authorization" to "secret\r\nX-Test: value")) {
            shouldThrow<MetadataImportException> {
                validateHeader(name, value)
            }.message shouldBe "Invalid metadata authentication header"
        }
    }

    "credential configuration requires a supported type and a non-blank identity" {
        val options = RemoteMetadata()
        shouldThrow<IllegalArgumentException> { options.credentials(AwsCredentials::class, "repo") }
        shouldThrow<IllegalArgumentException> { options.credentials(PasswordCredentials::class.java, " ") }
    }
})
