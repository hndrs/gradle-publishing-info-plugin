package io.hndrs.gradle.plugin.imports

import io.hndrs.gradle.plugin.imports.MetadataFormat.JSON
import io.hndrs.gradle.plugin.imports.MetadataFormat.YAML
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

internal class MetadataDocumentTest : StringSpec({
    "YAML uses the same model and null handling as JSON" {
        val yaml = """
            name: Library
            inceptionYear: "2021"
            description: |-
              First
              Second
            organization: {name: Example, url: null}
            developers:
              - id: alice
                roles: [maintainer]
                properties: null
            licenses: []
            properties: {enabled: "true"}
        """.trimIndent()
        val json = """
            {
              "name":"Library", "inceptionYear":"2021", "description":"First\nSecond",
              "organization":{"name":"Example"}, "developers":[{"id":"alice","roles":["maintainer"]}],
              "licenses":[], "properties":{"enabled":"true"}
            }
        """.trimIndent()
        YAML.parse(yaml) shouldBe JSON.parse(json)
    }

    "JSON imports never fall back to YAML" {
        shouldThrow<MetadataImportException> { JSON.parse("name: Library") }
    }

    "invalid YAML fails without including source values" {
        for (document in listOf(
            "name: [SECRET",
            "name: SECRET\nname: duplicate",
            "name: SECRET\n---\nname: second",
            "unknown: SECRET",
            "properties: {key: true}",
            "inceptionYear: 2021",
            "properties: {1: SECRET}",
            "licenses: [null]",
            "developers: &people [*people]",
            "name: !!int SECRET"
        )) {
            val failure = shouldThrow<MetadataImportException> { YAML.parse(document) }
            failure.message.orEmpty() shouldNotContain "SECRET"
        }
    }

    "null fields behave like omitted fields including collections with defaults" {
        JSON.parse(
            """
            {
              "name": null, "organization": null, "properties": null, "licenses": null,
              "developers": [{"email": null, "roles": null, "properties": null}],
              "mailingLists": [{"otherArchives": null}]
            }
            """.trimIndent()
        ) shouldBe JSON.parse("""{"developers":[{}],"mailingLists":[{}]}""")
    }

    "JSON rejects unknown fields, null entries and non-string values" {
        for (document in listOf(
            """{"organization":{"typo":"x"}}""",
            "null",
            """{"developers":[{"roles":[null]}]}""",
            """{"properties":{"key":null}}""",
            """{"developers":[null]}""",
            """{"properties":{"key":true}}""",
            """{"inceptionYear":2021}""",
            """{"contributors":[{"id":"invalid"}]}""",
            """{"name":"first"} {"name":"second"}"""
        )) {
            shouldThrow<MetadataImportException> { JSON.parse(document) }
        }
    }

    "a schema reference is optional and never fetched" {
        JSON.parse("""{"${'$'}schema":"https://example.invalid/schema","name":"Local"}""").name shouldBe "Local"
    }
})
