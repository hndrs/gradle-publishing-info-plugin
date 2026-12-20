package io.hndrs.gradle.plugin.imports

import java.util.Base64

internal data class MetadataCredentials(val scheme: AuthenticationScheme, val identity: String)

private val headerName = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")

internal enum class AuthenticationScheme(val nameSuffix: String, val valueSuffix: String) {
    BASIC("Username", "Password"),
    HEADER("AuthHeaderName", "AuthHeaderValue");

    fun header(name: String?, value: String?): Pair<String, String> {
        if (name.isNullOrBlank() || value.isNullOrBlank()) {
            throw MetadataImportException("Missing metadata credentials")
        }
        return when (this) {
            BASIC -> {
                val token = Base64.getEncoder().encodeToString("$name:$value".toByteArray())
                "Authorization" to "Basic $token"
            }
            HEADER -> {
                if (!headerName.matches(name) || value.any { it.isISOControl() }) {
                    throw MetadataImportException("Invalid metadata authentication header")
                }
                name to value
            }
        }
    }
}
