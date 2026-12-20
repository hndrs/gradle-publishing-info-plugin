package io.hndrs.gradle.plugin.imports

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

internal class MetadataDocumentTest : StringSpec({
    "JSON rejects unknown fields, nulls and non-string values" {
        for (document in listOf(
            """{"organization":{"typo":"x"}}""",
            """{"name":null}""",
            """{"developers":[null]}""",
            """{"properties":{"key":true}}""",
            """{"inceptionYear":2021}""",
            """{"contributors":[{"id":"invalid"}]}""",
            """{"name":"first"} {"name":"second"}"""
        )) {
            shouldThrow<MetadataImportException> { parseMetadata(document) }
        }
    }

    "a schema reference is optional and never fetched" {
        parseMetadata("""{"${'$'}schema":"https://example.invalid/schema","name":"Local"}""").name shouldBe "Local"
    }

    "imports are limited to one MiB" {
        shouldThrow<MetadataImportException> { ByteArray(1024 * 1024 + 1).inputStream().readMetadata() }
    }
})
