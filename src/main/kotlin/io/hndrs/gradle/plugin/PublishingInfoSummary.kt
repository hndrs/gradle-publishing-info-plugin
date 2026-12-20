package io.hndrs.gradle.plugin

import java.net.URI
import java.net.URISyntaxException

private const val UNSET = "<unset>"
private const val REDACTED = "<redacted>"
private val controlCharacters = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]")

/** Formats shared settings for debug logging. Only call this when debug logging is enabled. */
internal fun PublishingInfoExtension.metadataSummary(): String = buildString {
    appendLine("Shared metadata:")
    appendLine("  Name: ${name.orNull.display()}")
    appendLine("  Description: ${description.orNull.display()}")
    appendLine("  Inception year: ${inceptionYear.orNull.display()}")
    appendLine("  URL: ${url.orNull.displayUrl()}")

    val org = organization.orNull
    appendLine("  Organization:")
    appendLine("    Name: ${org?.name?.orNull.display()}")
    appendLine("    URL: ${org?.url?.orNull.displayUrl()}")

    val source = scm.orNull
    appendLine("  SCM:")
    appendLine("    URL: ${source?.url?.orNull.displayUrl()}")
    appendLine("    Connection: ${if (source?.connection?.isPresent == true) "configured" else UNSET}")
    appendLine("    Developer connection: ${if (source?.developerConnection?.isPresent == true) "configured" else UNSET}")
    appendLine("    Tag: ${source?.tag?.orNull.display()}")

    val issues = issueManagement.orNull
    appendLine("  Issue management:")
    appendLine("    System: ${issues?.system?.orNull.display()}")
    appendLine("    URL: ${issues?.url?.orNull.displayUrl()}")

    val ci = ciManagement.orNull
    appendLine("  CI management:")
    appendLine("    System: ${ci?.system?.orNull.display()}")
    appendLine("    URL: ${ci?.url?.orNull.displayUrl()}")

    entries("Licenses", licenses.get()) {
        if (it is DiscoveredLicense) "${it.name.get()} (from ${it.sourceFile.get()})" else it.name.orNull
    }
    entries("Developers", developers.get()) { it.id.orNull?.takeIf(String::isNotBlank) ?: it.name.orNull }
    entries("Contributors", contributors.get()) { it.name.orNull }
    entries("Mailing lists", mailingLists.get()) { it.name.orNull }
    entries("Properties", properties.keySet().get()) { it }
}.trimEnd()

private fun <T> StringBuilder.entries(label: String, items: Collection<T>, name: (T) -> String?) {
    appendLine("  $label (${items.size}):")
    for (item in items) appendLine("    - ${name(item).display()}")
}

private fun String?.display(): String = when {
    this == null -> UNSET
    '@' in this || "://" in this -> REDACTED
    else -> replace(controlCharacters, " ")
}

private fun String?.displayUrl(): String {
    if (this == null) return UNSET
    val uri = try {
        URI(this)
    } catch (_: URISyntaxException) {
        return REDACTED
    }
    if (uri.host == null || '@' in uri.path) return REDACTED
    if (!uri.scheme.equals("https", ignoreCase = true) && !uri.scheme.equals("http", ignoreCase = true)) return REDACTED
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return "${uri.scheme}://${uri.host}$port${uri.rawPath}"
}
