package io.hndrs.gradle.plugin

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

internal class PublishingInfoExtensionTest : FunSpec({
    test("publishing metadata is empty and root inheritance is disabled by default") {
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
