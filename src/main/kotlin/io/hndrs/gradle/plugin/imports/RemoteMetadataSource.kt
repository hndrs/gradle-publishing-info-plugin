package io.hndrs.gradle.plugin.imports

import org.gradle.api.invocation.Gradle
import org.gradle.api.provider.Property
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File
import java.io.IOException
import java.io.Serializable
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.HexFormat

internal fun MetadataSource.validateRemoteOptions() {
    if (uri.host == null || uri.userInfo != null || uri.fragment != null || uri.query != null) {
        throw MetadataImportException("Expected a metadata URL without credentials, query or fragment")
    }
    val allowHttp = options.allowInsecureProtocol && options.credentials == null
    if (uri.scheme != "https" && !(uri.scheme == "http" && allowHttp)) {
        throw MetadataImportException("Use HTTPS for remote metadata")
    }
    if (options.cacheFor.isNegative) throw MetadataImportException("Expected a non-negative cache duration")
}

internal fun MetadataSource.download(providers: ProviderFactory, gradle: Gradle): String {
    val credentials = options.credentials
    val key = listOf(uri, format, credentials?.cacheType, credentials?.identity).joinToString("\n")
    val cache = File(gradle.gradleUserHomeDir, "caches/publishing-info/${key.toByteArray().sha256()}")
    val result = providers.of(RemoteMetadataSource::class.java) {
        parameters.uri.set(uri)
        parameters.format.set(format)
        parameters.cache.set(cache)
        parameters.ttl.set(options.cacheFor.seconds)
        credentials?.configure(parameters, providers)
        parameters.offline.set(gradle.startParameter.isOffline)
        // Gradle replays these parameters on configuration cache hits. Only invalidate older downloads.
        if (gradle.startParameter.isRefreshDependencies) {
            parameters.refreshBefore.set(System.currentTimeMillis())
        }
    }.get()
    return when (result) {
        is Download.Success -> result.text
        is Download.Failure -> throw MetadataImportException(result.reason)
    }
}

// Expected download failures are values so Gradle does not also report a broken configuration cache input.
internal sealed interface Download : Serializable {
    data class Success(val text: String) : Download
    data class Failure(val reason: String) : Download
}

private fun ByteArray.sha256() = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(this))

/** Recheck freshness on configuration cache reuse. Only the resulting content is a build input. */
internal abstract class RemoteMetadataSource : ValueSource<Download, RemoteMetadataSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val uri: Property<URI>
        val format: Property<MetadataFormat>
        val cache: Property<File>
        val ttl: Property<Long>
        val headerName: Property<String>
        val headerValue: Property<String>
        val offline: Property<Boolean>
        val refreshBefore: Property<Long>
    }

    override fun obtain(): Download = try {
        Download.Success(readMetadata())
    } catch (failure: MetadataImportException) {
        Download.Failure(failure.message ?: "Metadata import failed")
    } catch (_: IOException) {
        Download.Failure("Cannot download or cache metadata")
    }

    private fun readMetadata(): String {
        val file = parameters.cache.get()
        val offline = parameters.offline.get()
        val downloadedAt = file.lastModified()
        val age = (System.currentTimeMillis() - downloadedAt) / 1000
        val fresh = downloadedAt >= parameters.refreshBefore.getOrElse(0L) && age in 0 until parameters.ttl.get()
        return if (file.isFile && (offline || fresh)) {
            file.readBytes().decodeToString(throwOnInvalidSequence = true)
        } else {
            if (offline) throw MetadataImportException("No cached metadata available offline")
            val bytes = fetch()
            val text = bytes.decodeToString(throwOnInvalidSequence = true)
            // Do not replace a good offline copy with an invalid response.
            parameters.format.get().parse(text)
            file.store(bytes)
            text
        }
    }

    private fun fetch(): ByteArray {
        val connection = parameters.uri.get().toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            parameters.headerName.orNull?.let { name ->
                val value = parameters.headerValue.orNull
                validateHeader(name, value)
                connection.setRequestProperty(name, value)
            }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw MetadataImportException("Metadata request returned HTTP $status")
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun File.store(bytes: ByteArray) {
        val directory = Files.createDirectories(parentFile.toPath())
        val temp = Files.createTempFile(directory, "download-", ".tmp")
        try {
            Files.write(temp, bytes)
            Files.move(temp, toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
