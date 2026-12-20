package io.hndrs.gradle.plugin.imports

import org.gradle.api.invocation.Gradle
import org.gradle.api.provider.Property
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import java.util.HexFormat

private val checksumPattern = Regex("[a-fA-F0-9]{64}")

internal fun MetadataSource.download(providers: ProviderFactory, gradle: Gradle): String {
    if (uri.host == null || uri.userInfo != null || uri.fragment != null || uri.query != null) {
        throw MetadataImportException("Expected a metadata URL without credentials, query or fragment")
    }
    val allowHttp = options.allowInsecureProtocol && options.credentials == null
    if (uri.scheme != "https" && !(uri.scheme == "http" && allowHttp)) {
        throw MetadataImportException("Use HTTPS for remote metadata")
    }
    if (options.cacheFor.isNegative) throw MetadataImportException("Expected a non-negative cache duration")
    if (options.sha256?.matches(checksumPattern) == false) throw MetadataImportException("Expected a SHA-256 checksum")
    val key = listOf(uri, options.credentials.orEmpty(), options.sha256.orEmpty()).joinToString("\n")
    val cache = File(gradle.gradleUserHomeDir, "caches/publishing-info/${key.toByteArray().sha256()}")
    return providers.of(RemoteMetadataSource::class.java) {
        parameters.uri.set(uri)
        parameters.cache.set(cache)
        parameters.ttl.set(options.cacheFor.seconds)
        parameters.checksum.set(options.sha256)
        parameters.authenticated.set(options.credentials != null)
        options.credentials?.let { identity ->
            parameters.username.set(providers.gradleProperty("${identity}Username"))
            parameters.password.set(providers.gradleProperty("${identity}Password"))
        }
        parameters.offline.set(gradle.startParameter.isOffline)
        parameters.refresh.set(gradle.startParameter.isRefreshDependencies)
    }.get()
}

private fun ByteArray.sha256() = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(this))

/** Recheck freshness on configuration cache reuse. Only the resulting content is a build input. */
internal abstract class RemoteMetadataSource : ValueSource<String, RemoteMetadataSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val uri: Property<URI>
        val cache: Property<File>
        val ttl: Property<Long>
        val checksum: Property<String>
        val username: Property<String>
        val password: Property<String>
        val authenticated: Property<Boolean>
        val offline: Property<Boolean>
        val refresh: Property<Boolean>
    }

    override fun obtain(): String = try {
        val file = parameters.cache.get()
        val offline = parameters.offline.get()
        val age = (System.currentTimeMillis() - file.lastModified()) / 1000
        if (file.isFile && (offline || !parameters.refresh.get() && age in 0 until parameters.ttl.get())) {
            verify(file.inputStream().use { it.readMetadata() })
        } else {
            if (offline) throw MetadataImportException("No cached metadata available offline")
            val bytes = fetch()
            val text = verify(bytes)
            // Do not replace a good offline copy with an invalid response.
            parseMetadata(text)
            file.store(bytes)
            text
        }
    } catch (_: IOException) {
        throw MetadataImportException("Cannot download or cache metadata")
    }

    private fun verify(bytes: ByteArray): String {
        val checksum = parameters.checksum.orNull
        if (checksum != null && !bytes.sha256().equals(checksum, ignoreCase = true)) {
            throw MetadataImportException("Metadata SHA-256 mismatch")
        }
        return bytes.decodeToString(throwOnInvalidSequence = true)
    }

    private fun fetch(): ByteArray {
        val connection = parameters.uri.get().toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            if (parameters.authenticated.get()) {
                if (!parameters.username.isPresent || !parameters.password.isPresent) {
                    throw MetadataImportException("Missing metadata credentials")
                }
                val token = "${parameters.username.get()}:${parameters.password.get()}".toByteArray()
                connection.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(token))
            }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw MetadataImportException("Metadata request returned HTTP $status")
            return connection.inputStream.use { it.readMetadata() }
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
