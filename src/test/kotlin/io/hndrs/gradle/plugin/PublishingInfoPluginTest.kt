package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

internal class PublishingInfoPluginTest : StringSpec({
    "settings metadata is optional" {
        val info = ProjectBuilder.builder().build().objects.newInstance(PublishingInfoExtension::class.java)
        assertSoftly(info) {
            name.orNull.shouldBeNull()
            description.orNull.shouldBeNull()
            inceptionYear.orNull.shouldBeNull()
            url.orNull.shouldBeNull()
            scm.orNull.shouldBeNull()
            organization.orNull.shouldBeNull()
            licenses.get().shouldBeEmpty()
            developers.get().shouldBeEmpty()
            contributors.get().shouldBeEmpty()
        }
    }

    "repeated blocks collect licenses and configure the same organization" {
        val info = ProjectBuilder.builder().build().objects.newInstance(PublishingInfoExtension::class.java)
        info.license { name.set("MIT") }
        info.license { name.set("Apache-2.0") }
        info.organization { name.set("Example") }
        info.organization { url.set("https://example.org") }

        info.licenses.get().map { it.name.get() } shouldBe listOf("MIT", "Apache-2.0")
        assertSoftly(info.organization.get()) {
            name.get() shouldBe "Example"
            url.get() shouldBe "https://example.org"
        }
    }
})
