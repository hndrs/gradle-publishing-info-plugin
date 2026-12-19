package io.hndrs.gradle.plugin

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

internal class PublishingInfoExtensionTest : StringSpec({
    "publishing metadata is empty and root inheritance is disabled by default" {
        val extension = PublishingInfoExtension()

        extension.applyFromRoot shouldBe false
        extension.inceptionYear.shouldBeNull()
        extension.description.shouldBeNull()
        extension.license.shouldBeNull()
        extension.name.shouldBeNull()
        extension.scm.shouldBeNull()
        extension.url.shouldBeNull()
        extension.organization.shouldBeNull()
        extension.developers.shouldBeEmpty()
        extension.contributers.shouldBeEmpty()
    }
})
