package io.hndrs.gradle.plugin.imports

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.exceptions.YamlEngineException

internal class MetadataImportException(message: String) : RuntimeException(message)

// A null collection with an empty default should behave like an omitted field.
private val metadataJson = Json { coerceInputValues = true }

// Avoid expanding recursive collections. Use the same input size policy as JSON.
private val yamlSettings = LoadSettings.builder()
    .setMaxAliasesForCollections(0)
    .setCodePointLimit(Int.MAX_VALUE)
    .build()

internal enum class MetadataFormat {
    JSON, YAML;

    fun parse(text: String): MetadataDocument = try {
        when (this) {
            JSON -> metadataJson.decodeFromString<MetadataDocument>(text)
            YAML -> {
                val document = Load(yamlSettings).loadFromString(text)
                metadataJson.decodeFromJsonElement<MetadataDocument>(document.toMetadataElement())
            }
        }
    } catch (_: SerializationException) {
        // Parser diagnostics may contain private metadata.
        throw MetadataImportException("Invalid $name metadata")
    } catch (_: YamlEngineException) {
        throw MetadataImportException("Invalid YAML metadata")
    }
}

private fun Any?.toMetadataElement(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is List<*> -> JsonArray(map { it.toMetadataElement() })
    is Map<*, *> -> JsonObject(entries.associate { (key, value) ->
        if (key !is String) throw MetadataImportException("Expected a string key in YAML metadata")
        key to value.toMetadataElement()
    })
    else -> throw MetadataImportException("Quote numbers and booleans in YAML metadata")
}
