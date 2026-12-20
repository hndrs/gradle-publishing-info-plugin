package io.hndrs.gradle.plugin

import java.util.Properties

/** Store only safe diagnostics until the settings or project scope is known. */
internal data class ShortcutError(val field: String, val title: String, val solution: String)

private val pathSegment = Regex("[A-Za-z0-9._-]+")

/** Supply repository defaults without inspecting the checkout or contacting the host. */
internal fun PublishingInfoExtension.repository(host: String, path: String, subgroups: Boolean = false) {
    val parts = path.split('/')
    val validSize = if (subgroups) parts.size >= 2 else parts.size == 2
    if (!validSize || path.endsWith(".git") || parts.any { it == "." || it == ".." || !pathSegment.matches(it) }) {
        shortcutErrors += ShortcutError(
            host.substringBefore('.'), "Invalid repository path",
            "Use a $host path like 'owner/project' without a URL or .git suffix."
        )
        return
    }

    val homepage = "https://$host/$path"
    url.convention(homepage)
    scm {
        url.convention(homepage)
        connection.convention("scm:git:$homepage.git")
        developerConnection.convention("scm:git:ssh://git@$host/$path.git")
    }
}

private val spdxLicenses by lazy {
    val resource = checkNotNull(PublishingInfoExtension::class.java.getResource("spdx.properties"))
    Properties().apply { resource.openStream().bufferedReader().use { load(it) } }
}

internal fun spdxLicenseName(id: String): String? = spdxLicenses.getProperty(id)
