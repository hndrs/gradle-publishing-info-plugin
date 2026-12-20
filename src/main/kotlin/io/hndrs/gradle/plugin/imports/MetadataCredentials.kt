package io.hndrs.gradle.plugin.imports

import org.gradle.api.credentials.Credentials
import org.gradle.api.credentials.HttpHeaderCredentials
import org.gradle.api.credentials.PasswordCredentials
import org.gradle.api.provider.ProviderFactory
import java.util.Base64

internal class MetadataCredentials(type: Class<out Credentials>, val identity: String) {
    private val basic = PasswordCredentials::class.java.isAssignableFrom(type)

    init {
        require(identity.isNotBlank()) { "Provide a metadata credentials identity" }
        require(basic || type == HttpHeaderCredentials::class.java) {
            "Use PasswordCredentials or HttpHeaderCredentials for metadata"
        }
    }

    // Keep existing cache keys independent of the actual secrets.
    val cacheType = if (basic) "BASIC" else "HEADER"

    fun configure(parameters: RemoteMetadataSource.Parameters, providers: ProviderFactory) {
        if (basic) {
            parameters.headerName.set("Authorization")
            val username = providers.gradleProperty("${identity}Username")
            val password = providers.gradleProperty("${identity}Password")
            parameters.headerValue.set(username.zip(password, ::basicAuthorization))
        } else {
            // An absent name means anonymous access. An empty name fails only when fetching.
            parameters.headerName.set(providers.gradleProperty("${identity}AuthHeaderName").orElse(""))
            parameters.headerValue.set(providers.gradleProperty("${identity}AuthHeaderValue"))
        }
    }
}

private val headerName = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")

internal fun basicAuthorization(username: String, password: String): String {
    if (username.isBlank() || password.isBlank()) return ""
    return "Basic " + Base64.getEncoder().encodeToString("$username:$password".toByteArray())
}

internal fun validateHeader(name: String, value: String?) {
    if (name.isBlank() || value.isNullOrBlank()) {
        throw MetadataImportException("Missing metadata credentials")
    }
    if (!headerName.matches(name) || value.any { it.isISOControl() }) {
        throw MetadataImportException("Invalid metadata authentication header")
    }
}
