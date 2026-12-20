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

/** Download settings for a single JSON source. */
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
        require(identity.isNotBlank()) { "Provide a metadata credentials identity" }
        val scheme = when {
            PasswordCredentials::class.java.isAssignableFrom(type) -> AuthenticationScheme.BASIC
            type == HttpHeaderCredentials::class.java -> AuthenticationScheme.HEADER
            else -> throw IllegalArgumentException("Use PasswordCredentials or HttpHeaderCredentials for metadata")
        }
        credentials = MetadataCredentials(scheme, identity)
    }
}

internal class MetadataSource(val uri: URI, val options: RemoteMetadata = RemoteMetadata()) {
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
        return parseMetadata(text)
    }
}

internal fun PublishingInfoExtension.loadImports(
    providers: ProviderFactory, gradle: Gradle, objects: ObjectFactory, findings: MetadataProblemCollector
) {
    if (imports.isEmpty()) return
    val documents = imports.mapIndexedNotNull { index, source ->
        try {
            source.read(providers, gradle)
        } catch (failure: MetadataImportException) {
            val label = if (source.uri.scheme == "file") source.uri.path?.substringAfterLast('/') else source.uri.host
            findings.add(
                "import ${index + 1} (${label ?: "unknown source"})", failure.message ?: "Metadata import failed",
                "Check the source and its format against the publishing info schema.", Severity.ERROR
            )
            null
        }
    }
    imports.clear()
    applyImports(documents, objects)
}
