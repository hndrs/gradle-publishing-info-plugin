package io.hndrs.gradle.plugin.imports

import io.hndrs.gradle.plugin.imports.MetadataFormat.JSON
import io.hndrs.gradle.plugin.imports.MetadataFormat.YAML
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

internal class MetadataParserTest : StringSpec({
    // JSON syntax is valid YAML too, so both parsers can use the same schema examples.
    for (format in MetadataFormat.entries) {
        "$format parses nested metadata and preserves an explicitly empty list" {
            val input = """
                {
                  "name": "Library",
                  "inceptionYear": "2021",
                  "organization": {"name": "Example"},
                  "developers": [{"id": "alice", "roles": ["maintainer"]}],
                  "licenses": [],
                  "properties": {"enabled": "true"}
                }
            """.trimIndent()

            format.parse(input) shouldBe MetadataDocument(
                name = "Library",
                inceptionYear = "2021",
                organization = MetadataDocument.Organization(name = "Example"),
                developers = listOf(MetadataDocument.Developer(id = "alice", roles = setOf("maintainer"))),
                licenses = emptyList(),
                properties = mapOf("enabled" to "true")
            )
        }

        "$format treats null fields as omitted and preserves collection defaults" {
            val input = """
                {
                  "name": null, "organization": null, "properties": null, "licenses": null,
                  "developers": [{"email": null, "roles": null, "properties": null}],
                  "mailingLists": [{"otherArchives": null}]
                }
            """.trimIndent()

            format.parse(input) shouldBe MetadataDocument(
                developers = listOf(MetadataDocument.Developer()),
                mailingLists = listOf(MetadataDocument.MailingList())
            )
        }

        "$format preserves the optional schema reference" {
            val schema = "https://example.invalid/schema"
            format.parse("""{"${'$'}schema":"$schema","name":"Local"}""") shouldBe
                MetadataDocument(schema = schema, name = "Local")
        }

        fun rejects(scenario: String, input: String) {
            "$format rejects $scenario" {
                shouldThrow<MetadataImportException> { format.parse(input) }
            }
        }

        rejects("a null document", "null")
        rejects("unknown top-level fields", """{"unknown":"value"}""")
        rejects("unknown organization fields", """{"organization":{"typo":"value"}}""")
        rejects("developer IDs on contributors", """{"contributors":[{"id":"alice"}]}""")
        rejects("null developers", """{"developers":[null]}""")
        rejects("null licenses", """{"licenses":[null]}""")
        rejects("null developer roles", """{"developers":[{"roles":[null]}]}""")
        rejects("null property values", """{"properties":{"key":null}}""")
        rejects("boolean property values", """{"properties":{"key":true}}""")
        rejects("numeric inception years", """{"inceptionYear":2021}""")

        "$format deserialization errors omit private field names and parser causes" {
            val failure = shouldThrow<MetadataImportException> {
                format.parse("""{"PRIVATE_FIELD":"PRIVATE_VALUE"}""")
            }
            assertSoftly(failure) {
                message shouldBe "Invalid $format metadata"
                cause shouldBe null
            }
        }
    }

    "JSON never falls back to YAML syntax" {
        shouldThrow<MetadataImportException> { JSON.parse("name: Library") }
    }

    "JSON rejects a second document" {
        shouldThrow<MetadataImportException> { JSON.parse("""{"name":"first"} {"name":"second"}""") }
    }

    "YAML preserves literal block line breaks and parses indented lists" {
        val input = """
            description: |-
              First
              Second
            developers:
              - id: alice
                roles: [maintainer]
        """.trimIndent()

        YAML.parse(input) shouldBe MetadataDocument(
            description = "First\nSecond",
            developers = listOf(MetadataDocument.Developer(id = "alice", roles = setOf("maintainer")))
        )
    }

    "YAML rejects duplicate keys" {
        shouldThrow<MetadataImportException> { YAML.parse("name: first\nname: duplicate") }
    }

    "YAML rejects multiple documents" {
        shouldThrow<MetadataImportException> { YAML.parse("name: first\n---\nname: second") }
    }

    "YAML rejects non-string property keys" {
        shouldThrow<MetadataImportException> { YAML.parse("properties: {1: value}") }
    }

    "YAML rejects recursive collection aliases" {
        shouldThrow<MetadataImportException> { YAML.parse("developers: &people [*people]") }
    }

    "YAML rejects invalid explicitly tagged integers" {
        shouldThrow<MetadataImportException> { YAML.parse("name: !!int invalid") }
    }

    "YAML syntax errors omit private source text and parser causes" {
        val failure = shouldThrow<MetadataImportException> { YAML.parse("name: [PRIVATE_VALUE") }
        assertSoftly(failure) {
            message shouldBe "Invalid YAML metadata"
            cause shouldBe null
        }
    }
})
