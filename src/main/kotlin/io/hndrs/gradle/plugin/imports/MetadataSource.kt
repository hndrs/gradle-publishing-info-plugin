package io.hndrs.gradle.plugin.imports

import io.hndrs.gradle.plugin.PublishingInfoExtension
import io.hndrs.gradle.plugin.validation.MetadataProblemCollector
import org.gradle.api.credentials.Credentials
import org.gradle.api.credentials.HttpHeaderCredentials
import org.gradle.api.credentials.PasswordCredentials
import org.gradle.api.invocation.Gradle
import org.gradle.api.model.ObjectFactory
import org.gradle.api.problems.Severity
import org.gradle.api.provider.ProviderFactory
import java.io.File
import java.io.IOException
import java.net.URI
import java.time.Duration
import kotlin.reflect.KClass

/** Download settings for a single remote source. */
class RemoteMetadata {
    /** Plain HTTP is only available for unauthenticated sources. */
    var allowInsecureProtocol = false

    /** How long a cached response may be reused online. */
    var cacheFor: Duration = Duration.ofHours(24)

    internal var credentials: MetadataCredentials? = null
        private set

    /** Resolve [PasswordCredentials] or [HttpHeaderCredentials] from Gradle properties prefixed by [identity]. */
    fun credentials(type: KClass<out Credentials>, identity: String) = credentials(type.java, identity)

    /** Java and Groovy equivalent of the Kotlin credentials DSL. */
    fun credentials(type: Class<out Credentials>, identity: String) {
        credentials = MetadataCredentials(type, identity)
    }
}

internal class MetadataSource(val uri: URI, val format: MetadataFormat, val options: RemoteMetadata) {
    fun read(providers: ProviderFactory, gradle: Gradle): MetadataDocument {
        val text = if (uri.scheme == "file") {
            if (uri.isOpaque || uri.authority != null || uri.query != null || uri.fragment != null) {
                throw MetadataImportException("Expected a local file URI")
            }
            try {
                File(uri).readBytes().decodeToString(throwOnInvalidSequence = true)
            } catch (_: IOException) {
                throw MetadataImportException("Cannot read metadata file")
            }
        } else {
            download(providers, gradle)
        }
        return format.parse(text)
    }
}

/** Keep a mixed import list together so later sources still take precedence. */
internal fun PublishingInfoExtension.prepareImports(
    providers: ProviderFactory, gradle: Gradle, objects: ObjectFactory, findings: MetadataProblemCollector
) {
    if (imports.all { it.uri.scheme == "file" }) {
        loadImports(providers, gradle, objects, findings)
        return
    }
    imports.forEachIndexed { index, source ->
        if (source.uri.scheme == "file") return@forEachIndexed
        try {
            source.validateRemoteOptions()
        } catch (failure: MetadataImportException) {
            findings.importFailure(index, source, failure)
        }
    }
}

/**
 * Reads queued sources after the DSL block is complete. Records each failed import
 * in [findings] so validation can report all problems for this scope together.
 */
internal fun PublishingInfoExtension.loadImports(
    providers: ProviderFactory, gradle: Gradle, objects: ObjectFactory, findings: MetadataProblemCollector
) {
    if (imports.isEmpty()) return
    val documents = imports.mapIndexedNotNull { index, source ->
        try {
            source.read(providers, gradle)
        } catch (failure: MetadataImportException) {
            findings.importFailure(index, source, failure)
            null
        }
    }
    imports.clear()
    applyImports(documents, objects)
}

private fun MetadataProblemCollector.importFailure(index: Int, source: MetadataSource, failure: MetadataImportException) {
    val label = if (source.uri.scheme == "file") source.uri.path?.substringAfterLast('/') else source.uri.host
    add(
        "import ${index + 1} (${label ?: "unknown source"})", failure.message ?: "Metadata import failed",
        "Check the source and its format against the publishing info schema.", Severity.ERROR
    )
}
