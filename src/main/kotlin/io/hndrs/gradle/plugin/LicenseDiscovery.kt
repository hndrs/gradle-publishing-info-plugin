package io.hndrs.gradle.plugin

import org.gradle.api.initialization.Settings
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.publish.maven.MavenPom
import org.gradle.api.publish.maven.MavenPomLicense

private val candidates = listOf("LICENSE", "LICENSE.md", "LICENSE.txt", "COPYING")
private val whitespace = Regex("\\s+")
private val copyrightLine = Regex("""Copyright (?:\(c\)|©) \d{4} [^\r\n]+""")

// A discovered entry is a fallback even when the publication declares its own licenses.
internal interface DiscoveredLicense : MavenPomLicense {
    val sourceFile: Property<String>
}

internal fun Settings.discoverLicenses(objects: ObjectFactory): List<MavenPomLicense> {
    val file = candidates.map(layout.rootDirectory::file).filter { it.asFile.isFile }.singleOrNull()
        ?: return emptyList()
    val text = providers.fileContents(file).asText.orNull ?: return emptyList()
    val match = KnownLicense.match(text) ?: return emptyList()
    val license = objects.newInstance(DiscoveredLicense::class.java)
    license.sourceFile.set(file.asFile.name)
    license.name.set(match.title)
    license.url.set(match.url)
    return listOf(license)
}

// MavenPom only exposes an additive licenses DSL. Check the final POM before adding a fallback.
internal fun MavenPom.useLicenseFallback(discovered: DiscoveredLicense) {
    val title = discovered.name.get()
    val link = discovered.url.get()
    withXml {
        val root = asNode()
        if ((root.get("licenses") as List<*>).isEmpty()) {
            val license = root.appendNode("licenses").appendNode("license")
            license.appendNode("name", title)
            license.appendNode("url", link)
        }
    }
}

internal enum class KnownLicense(val id: String, val title: String, val url: String) {
    MIT("MIT", "MIT License", "https://opensource.org/licenses/MIT"),
    APACHE_2_0("Apache-2.0", "Apache License, Version 2.0", "https://www.apache.org/licenses/LICENSE-2.0");

    private val reference by lazy {
        val resource = requireNotNull(KnownLicense::class.java.getResource("licenses/$id.txt"))
        normalize(resource.readText())
    }

    private fun normalize(text: String): String {
        val body = if (this == MIT) {
            text.trim().lineSequence()
                .dropWhile { it.isBlank() || it == "MIT License" || it == "# MIT License" }
                .dropWhile { it.isBlank() || copyrightLine.matches(it) }
                .joinToString(" ")
        } else {
            text
        }
        return body.trim().replace(whitespace, " ")
    }

    companion object {
        fun match(text: String): KnownLicense? {
            val content = text.removePrefix("\uFEFF").trim()
            return entries.firstOrNull {
                content == "SPDX-License-Identifier: ${it.id}" || it.normalize(content) == it.reference
            }
        }
    }
}
